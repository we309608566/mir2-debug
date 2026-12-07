#include <jni.h>
#include <GLES2/gl2.h>
#include <android/log.h>
#include <algorithm>
#include <array>
#include <chrono>
#include <cctype>
#include <cmath>
#include <cstdint>
#include <cstring>
#include <dirent.h>
#include <fstream>
#include <list>
#include <limits>
#include <condition_variable>
#include <atomic>
#include <deque>
#include <mutex>
#include <thread>
#include <unordered_set>
#include <string>
#include <sys/stat.h>
#include <unordered_map>
#include <utility>
#include <vector>

#define LOG_TAG "Mir2NativeEngine"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {
struct Frame { int w=0,h=0,px=0,py=0; uint32_t sourceIndex=0; std::vector<unsigned char> rgba; };
struct MapCell { int back=-1,middle=-1,front=-1,frontArea=0,doorIndex=0,doorOffset=0,animationFrames=0,animationTick=0,light=0; bool blend=false,blocked=false; };
struct MapScene {
 int width=0,height=0,stride=0; std::string path; std::vector<MapCell> cells;
 const MapCell* at(int x,int y) const { if(x<0||y<0||x>=width||y>=height)return nullptr; return &cells[size_t(x)*size_t(height)+size_t(y)]; }
};
struct MapLibrary { std::string wilPath; uint64_t wilSize=0; uint32_t wilHeader=0,wixHeader=0,recordSize=0,colorCount=256,bytesPerPixel=1; std::vector<uint32_t> offsets; std::array<unsigned char,1024> palette{}; };
// Worker thread calls the decoder before its implementation below.
bool decodeMapFrame(const MapLibrary&lib,uint32_t index,Frame&out);
struct MapTexture { GLuint id=0; int w=0,h=0,px=0,py=0; };
GLuint solidProgram=0, textureProgram=0;
GLint solidPos=-1, solidColor=-1, texPos=-1, texUv=-1, texSampler=-1;
int screenW=1, screenH=1;
float cameraZoom=1.0f;
float worldToScreenScale(){return (float(screenH)/600.0f)*cameraZoom;}
std::string resourceRoot, statusText="Waiting for /mir2/data/Hum.wil";
std::vector<Frame> frames;
std::vector<GLuint> textures;
std::unordered_map<uint32_t,size_t> frameSlot;
bool scanAttempted=false, texturesReady=false, mapLoadAttempted=false, mapLoaded=false;
MapScene mapScene;
std::unordered_map<std::string,MapLibrary> mapLibraries;
std::unordered_map<std::string,MapTexture> mapTextureCache;
std::list<std::string> mapTextureLru;
struct MapDecodeRequest { std::string root,library,key; int index=0; };
struct MapDecodeResult { std::string root,key; Frame frame; };
std::mutex mapDecodeMutex;
std::condition_variable mapDecodeCv;
std::deque<MapDecodeRequest> mapDecodeRequests;
std::deque<MapDecodeResult> mapDecodeResults;
std::unordered_set<std::string> mapDecodePending;
std::once_flag mapDecodeWorkerOnce;
std::atomic<bool> mapDecodeWorkerStarted{false};
uint64_t mapDecodeCompleted=0,mapUploadCount=0;
static constexpr size_t MAP_TEXTURE_CACHE_LIMIT=384;
static constexpr size_t MAP_DECODE_REQUEST_LIMIT=128;
static constexpr size_t MAP_DECODE_RESULT_LIMIT=8;
static constexpr uint64_t MAP_TEXTURE_CACHE_BYTE_LIMIT=96ull*1024ull*1024ull;
static constexpr uint64_t MAP_DECODED_FRAME_BYTE_LIMIT=8ull*1024ull*1024ull;
uint64_t mapTextureCacheBytes=0,mapDecodeQueueDrops=0,mapOversizeFrameDrops=0;
uint64_t mapTextureHits=0,mapTextureMisses=0,mapTextureEvictions=0;
std::chrono::steady_clock::time_point sceneClock{};
std::atomic<bool> humanDecodeStarted{false},humanDecodeReady{false};
size_t humanUploadCursor=0;
int direction=4, standFrame=0, walkFrame=0;
bool moveRequested=false, walking=false, runMode=false;
int requestedDirection=4, stepDx=0, stepDy=1, stepTiles=1;
int64_t worldTileX=0, worldTileY=0;
std::chrono::steady_clock::time_point standClock{}, walkClock{};
double walkProgress=0.0;
int activeStepMs=540, activeFrameMs=90, activeMoveTiles=1;
bool activeRun=false;
// Official Actor.pas routes both SM_WALK and SM_RUSH through ActWalk.
uint32_t movementActionStart(){return activeRun?128u:64u;}

uint16_t U16(const unsigned char*p){return static_cast<uint16_t>(p[0]|(uint16_t(p[1])<<8));}
int16_t I16(const unsigned char*p){return static_cast<int16_t>(U16(p));}
uint32_t U32(const unsigned char*p){return uint32_t(p[0])|(uint32_t(p[1])<<8)|(uint32_t(p[2])<<16)|(uint32_t(p[3])<<24);}
bool readAt(std::ifstream&f,uint64_t off,unsigned char*out,size_t n){
 f.clear();f.seekg(static_cast<std::streamoff>(off),std::ios::beg);if(!f.good())return false;
 f.read(reinterpret_cast<char*>(out),static_cast<std::streamsize>(n));return f.gcount()==static_cast<std::streamsize>(n);
}
std::string lower(std::string s){std::transform(s.begin(),s.end(),s.begin(),[](unsigned char c){return char(std::tolower(c));});return s;}
bool isDir(const std::string&p){struct stat st{};return stat(p.c_str(),&st)==0&&S_ISDIR(st.st_mode);}
bool findHum(const std::string&dir,int depth,std::string&out){
 if(depth>7)return false;DIR*d=opendir(dir.c_str());if(!d)return false;dirent*e;
 while((e=readdir(d))){
  if(!strcmp(e->d_name,".")||!strcmp(e->d_name,".."))continue;
  std::string p=dir+"/"+e->d_name;
  if(isDir(p)){if(findHum(p,depth+1,out)){closedir(d);return true;}}
  else if(lower(e->d_name)=="hum.wil"){
   std::string stem=p.substr(0,p.find_last_of('.'));struct stat st{};
   if(stat((stem+".WIX").c_str(),&st)==0||stat((stem+".wix").c_str(),&st)==0){out=p;closedir(d);return true;}
  }
 }
 closedir(d);return false;
}
GLuint shader(GLenum type,const char*src){
 GLuint s=glCreateShader(type);glShaderSource(s,1,&src,nullptr);glCompileShader(s);GLint ok=0;glGetShaderiv(s,GL_COMPILE_STATUS,&ok);
 if(!ok){char log[1024]={};glGetShaderInfoLog(s,sizeof(log),nullptr,log);LOGE("shader: %s",log);glDeleteShader(s);return 0;}return s;
}
GLuint program(const char*vsSrc,const char*fsSrc){
 GLuint vs=shader(GL_VERTEX_SHADER,vsSrc),fs=shader(GL_FRAGMENT_SHADER,fsSrc);if(!vs||!fs)return 0;
 GLuint p=glCreateProgram();glAttachShader(p,vs);glAttachShader(p,fs);glBindAttribLocation(p,0,"aPosition");glBindAttribLocation(p,1,"aUv");glLinkProgram(p);glDeleteShader(vs);glDeleteShader(fs);
 GLint ok=0;glGetProgramiv(p,GL_LINK_STATUS,&ok);if(!ok){char log[1024]={};glGetProgramInfoLog(p,sizeof(log),nullptr,log);LOGE("link: %s",log);glDeleteProgram(p);return 0;}return p;
}
void drawRect(float l,float t,float r,float b,float cr,float cg,float cb,float a){
 const GLfloat v[]={l,t,r,t,l,b,r,b};glUseProgram(solidProgram);glEnableVertexAttribArray(solidPos);
 glVertexAttribPointer(solidPos,2,GL_FLOAT,GL_FALSE,0,v);glUniform4f(solidColor,cr,cg,cb,a);glDrawArrays(GL_TRIANGLE_STRIP,0,4);glDisableVertexAttribArray(solidPos);
}
bool validLayout(std::ifstream&wil,std::ifstream&wix,uint64_t ws,uint64_t xs,const unsigned char*header,uint32_t count,bool modern,uint32_t bytesPerPixel){
 const uint32_t wh=modern?60:56,xh=modern?52:48,rs=modern?12:8;
 if(ws<uint64_t(wh)+1024||xs<xh)return false;
 if(modern&&U32(header+56)==0)return false;
 unsigned char xhbuf[52]{};if(!readAt(wix,0,xhbuf,xh))return false;
 if(modern&&U32(xhbuf+48)==0)return false;
 uint32_t n=U32(xhbuf+44);
 if(n<count||n>1000000||uint64_t(xh)+uint64_t(n)*4>xs)return false;
 for(uint32_t i=0;i<count;i++){
  unsigned char ob[4]{};if(!readAt(wix,xh+uint64_t(i)*4,ob,4))return false;
  uint32_t off=U32(ob);if(!off)continue;
  unsigned char info[12]{};if(uint64_t(off)+rs>ws||!readAt(wil,off,info,rs))return false;
  int w=I16(info),h=I16(info+2);if(w==0&&h==0)continue;
  if(w<=0||h<=0||w>8192||h>8192)return false;
  uint64_t stride=(uint64_t(w)*bytesPerPixel*8u+31u)/32u*4u;
  if(uint64_t(off)+rs+stride*uint64_t(h)>ws)return false;
 }
 return true;
}
bool validAnniversaryLayout(std::ifstream&wil,std::ifstream&wix,uint64_t ws,uint64_t xs,
                             uint32_t count,uint32_t wilHeaderSize,uint32_t wixHeaderSize,
                             uint32_t recordSize,uint32_t bytesPerPixel){
 if(ws<uint64_t(wilHeaderSize)+1024u||xs<wixHeaderSize)return false;
 unsigned char ixHeader[52]{};if(!readAt(wix,0,ixHeader,wixHeaderSize))return false;
 if(std::memcmp(ixHeader,"#INDX",5)!=0)return false;
 uint32_t indexCount=U32(ixHeader+44);
 if(indexCount!=count||uint64_t(wixHeaderSize)+uint64_t(indexCount)*4u>xs)return false;
 std::vector<uint32_t> offsets(count);
 for(uint32_t i=0;i<count;i++){
  unsigned char ob[4]{};if(!readAt(wix,uint64_t(wixHeaderSize)+uint64_t(i)*4u,ob,4))return false;
  offsets[i]=U32(ob);
 }
 for(uint32_t i=0;i<count;i++){
  const uint32_t off=offsets[i];if(off==0)continue;
  if(off<uint64_t(wilHeaderSize)+1024u||uint64_t(off)+recordSize>ws)return false;
  unsigned char info[12]{};if(!readAt(wil,off,info,recordSize))return false;
  int w=I16(info),h=I16(info+2);if(w<=0||h<=0||w>8192||h>8192)return false;
  uint64_t next=ws;
  for(uint32_t j=0;j<count;j++)if(offsets[j]>off&&uint64_t(offsets[j])<next)next=offsets[j];
  if(next<uint64_t(off)+recordSize)return false;
  const uint64_t available=next-uint64_t(off)-recordSize;
  const uint64_t tightStride=uint64_t(w)*bytesPerPixel;
  const uint64_t alignedStride=(tightStride+3u)&~uint64_t(3u);
  const uint64_t tightBytes=tightStride*uint64_t(h);
  const uint64_t alignedBytes=alignedStride*uint64_t(h);
  if(available<tightBytes&&available<alignedBytes)return false;
 }
 return true;
}

bool findNamedFile(const std::string&dir,const std::string&name,int depth,std::string&out){
 if(depth>8)return false;
 DIR*d=opendir(dir.c_str());if(!d)return false;
 dirent*e;const std::string wanted=lower(name);
 while((e=readdir(d))){
  if(!strcmp(e->d_name,".")||!strcmp(e->d_name,".."))continue;
  std::string p=dir+"/"+e->d_name;
  if(isDir(p)){if(findNamedFile(p,name,depth+1,out)){closedir(d);return true;}}
  else if(lower(e->d_name)==wanted){out=p;closedir(d);return true;}
 }
 closedir(d);return false;
}
bool findFirstMapFile(const std::string&dir,int depth,std::string&out){
 if(depth>8)return false;
 DIR*d=opendir(dir.c_str());if(!d)return false;
 dirent*e;std::vector<std::string> dirs,files;
 while((e=readdir(d))){
  if(!strcmp(e->d_name,".")||!strcmp(e->d_name,".."))continue;
  std::string p=dir+"/"+e->d_name;
  if(isDir(p))dirs.push_back(p);
  else {std::string n=lower(e->d_name);if(n.size()>4&&n.substr(n.size()-4)==".map")files.push_back(p);}
 }
 closedir(d);std::sort(files.begin(),files.end());if(!files.empty()){out=files.front();return true;}
 std::sort(dirs.begin(),dirs.end());for(const auto&p:dirs)if(findFirstMapFile(p,depth+1,out))return true;
 return false;
}
bool loadWilLibraryFiles(const std::string&wilPath,const std::string&wixPath,MapLibrary&lib){
 std::ifstream wil(wilPath,std::ios::binary),wix(wixPath,std::ios::binary);
 if(!wil.good()||!wix.good())return false;
 wil.seekg(0,std::ios::end);uint64_t ws=uint64_t(wil.tellg());wix.seekg(0,std::ios::end);uint64_t xs=uint64_t(wix.tellg());
 unsigned char header[60]{};if(ws<56u+1024u||xs<48u||!readAt(wil,0,header,60))return false;
 const bool anniversary=std::memcmp(header,"#ILIB",5)==0;
 uint32_t count=U32(header+44);if(!count||count>1000000)return false;
 uint32_t colorCount=anniversary?U32(header+48):U32(header+48);
 if(colorCount<1||colorCount>65536)colorCount=256;
 const uint32_t bytesPerPixel=colorCount>256?2u:1u;
 uint32_t wh=0,xh=0,rs=0;
 if(anniversary){
  // Delphi TWMImageHeader is String[40] followed by four 32-bit fields:
  // ImageCount@44, ColorCount@48, PaletteSize@52, VerFlag@56.
  // WIL.pas couples the WIL, WIX and frame-record sizes to VerFlag:
  // VerFlag==0 makes WIL.pas seek back four bytes and use compact
  // 56/48/8-byte structures; nonzero uses the full 60/52/12-byte records.
  const uint32_t versionFlag=U32(header+56);
  const bool compact=versionFlag==0;
  wh=compact?56u:60u;
  xh=compact?48u:52u;
  rs=compact?8u:12u;
  if(!validAnniversaryLayout(wil,wix,ws,xs,count,wh,xh,rs,bytesPerPixel))return false;
 }else{
  bool modern=validLayout(wil,wix,ws,xs,header,count,true,bytesPerPixel);
  bool legacy=validLayout(wil,wix,ws,xs,header,count,false,bytesPerPixel);
  if(modern==legacy)return false;
  wh=modern?60u:56u;xh=modern?52u:48u;rs=modern?12u:8u;
 }
 unsigned char ixHeader[52]{};if(!readAt(wix,0,ixHeader,xh))return false;
 uint32_t indexCount=U32(ixHeader+44);
 if((anniversary&&indexCount!=count)||(!anniversary&&indexCount<count)||
    indexCount>1000000||uint64_t(xh)+uint64_t(indexCount)*4u>xs)return false;
 lib=MapLibrary{};lib.wilPath=wilPath;lib.wilSize=ws;lib.wilHeader=wh;lib.wixHeader=xh;
 lib.recordSize=rs;lib.colorCount=colorCount;lib.bytesPerPixel=bytesPerPixel;lib.offsets.resize(indexCount);
 if(!readAt(wil,wh,lib.palette.data(),lib.palette.size()))return false;
 for(uint32_t i=0;i<indexCount;i++){unsigned char b[4]{};if(!readAt(wix,uint64_t(xh)+uint64_t(i)*4u,b,4))return false;lib.offsets[i]=U32(b);}
 LOGI("WIL/WIX ready: %s (%u images, %s layout, %u-bit)",wilPath.c_str(),indexCount,anniversary?"#ILIB/#INDX":"standard",bytesPerPixel*8u);
 return true;
}
bool loadMapLibraryFromRoot(const std::string&root,const std::string&base,MapLibrary&lib){
 std::string wilPath,wixPath;
 if(!findNamedFile(root,base+".wil",0,wilPath)||!findNamedFile(root,base+".wix",0,wixPath))return false;
 return loadWilLibraryFiles(wilPath,wixPath,lib);
}
bool loadMapLibrary(const std::string&base,MapLibrary&lib){return loadMapLibraryFromRoot(resourceRoot,base,lib);}

void mapDecodeWorker(){
 std::unordered_map<std::string,MapLibrary> workerLibraries;
 for(;;){
  MapDecodeRequest request;
  {
   std::unique_lock<std::mutex> lock(mapDecodeMutex);
   mapDecodeCv.wait(lock,[]{return !mapDecodeRequests.empty();});
   request=std::move(mapDecodeRequests.front());mapDecodeRequests.pop_front();
  }
  const std::string libraryKey=request.root+"|"+request.library;
  auto it=workerLibraries.find(libraryKey);
  if(it==workerLibraries.end()){
   MapLibrary library;
   if(!loadMapLibraryFromRoot(request.root,request.library,library)) {
    std::lock_guard<std::mutex> lock(mapDecodeMutex);mapDecodePending.erase(request.key);continue;
   }
   it=workerLibraries.emplace(libraryKey,std::move(library)).first;
  }
  MapDecodeResult result;result.root=request.root;result.key=request.key;
  if(decodeMapFrame(it->second,uint32_t(request.index),result.frame)){
   std::lock_guard<std::mutex> lock(mapDecodeMutex);
   if(result.frame.rgba.size()>MAP_DECODED_FRAME_BYTE_LIMIT){
    ++mapOversizeFrameDrops;mapDecodePending.erase(result.key);
   }else{
    while(mapDecodeResults.size()>=MAP_DECODE_RESULT_LIMIT){
     mapDecodePending.erase(mapDecodeResults.front().key);
     mapDecodeResults.pop_front();++mapDecodeQueueDrops;
    }
    mapDecodeResults.push_back(std::move(result));++mapDecodeCompleted;
   }
  }else{
   std::lock_guard<std::mutex> lock(mapDecodeMutex);mapDecodePending.erase(request.key);
  }
 }
}
void startMapDecodeWorker(){
 std::call_once(mapDecodeWorkerOnce,[]{
  std::thread(mapDecodeWorker).detach();mapDecodeWorkerStarted.store(true);
  LOGI("Map decode worker started; file IO and WIL/WIX pixel decode are off render thread");
 });
}
void requestMapDecode(const std::string&libraryName,int index,const std::string&key){
 std::lock_guard<std::mutex> lock(mapDecodeMutex);
 if(mapDecodePending.insert(key).second){
  if(mapDecodeRequests.size()>=MAP_DECODE_REQUEST_LIMIT){
   mapDecodePending.erase(key);++mapDecodeQueueDrops;return;
  }
  mapDecodeRequests.push_back({resourceRoot,libraryName,key,index});mapDecodeCv.notify_one();
 }
}
void uploadOneDecodedMapTexture(){
 MapDecodeResult result;
 {
  std::lock_guard<std::mutex> lock(mapDecodeMutex);
  while(!mapDecodeResults.empty()){
   result=std::move(mapDecodeResults.front());mapDecodeResults.pop_front();
   if(result.root==resourceRoot)break;
   mapDecodePending.erase(result.key);result.frame=Frame{};
  }
  if(result.frame.rgba.empty())return;
 }
 const uint64_t uploadBytes=uint64_t(result.frame.w)*uint64_t(result.frame.h)*4ull;
 if(uploadBytes>MAP_DECODED_FRAME_BYTE_LIMIT){
  std::lock_guard<std::mutex> lock(mapDecodeMutex);mapDecodePending.erase(result.key);
  ++mapOversizeFrameDrops;return;
 }
 GLuint tex=0;glGenTextures(1,&tex);if(!tex)return;
 glBindTexture(GL_TEXTURE_2D,tex);
 glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_NEAREST);
 glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
 glPixelStorei(GL_UNPACK_ALIGNMENT,1);
 glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA,result.frame.w,result.frame.h,0,GL_RGBA,GL_UNSIGNED_BYTE,result.frame.rgba.data());
 glBindTexture(GL_TEXTURE_2D,0);
 MapTexture meta{tex,result.frame.w,result.frame.h,result.frame.px,result.frame.py};
 auto replaced=mapTextureCache.find(result.key);
 if(replaced!=mapTextureCache.end()){
  if(replaced->second.id)glDeleteTextures(1,&replaced->second.id);
  mapTextureCacheBytes-=uint64_t(replaced->second.w)*uint64_t(replaced->second.h)*4ull;
  mapTextureLru.remove(result.key);
 }
 mapTextureCache[result.key]=meta;mapTextureLru.push_front(result.key);
 mapTextureCacheBytes+=uploadBytes;++mapUploadCount;
 {
  std::lock_guard<std::mutex> lock(mapDecodeMutex);mapDecodePending.erase(result.key);
 }
 // Bound GPU work to one map texture per frame to avoid upload bursts.
 while((mapTextureCache.size()>MAP_TEXTURE_CACHE_LIMIT||
        mapTextureCacheBytes>MAP_TEXTURE_CACHE_BYTE_LIMIT)&&!mapTextureLru.empty()){
  const std::string victim=mapTextureLru.back();mapTextureLru.pop_back();
  auto old=mapTextureCache.find(victim);if(old==mapTextureCache.end())continue;
  if(old->second.id)glDeleteTextures(1,&old->second.id);
  mapTextureCacheBytes-=uint64_t(old->second.w)*uint64_t(old->second.h)*4ull;
  mapTextureCache.erase(old);++mapTextureEvictions;
 }
}
bool decodeMapFrame(const MapLibrary&lib,uint32_t index,Frame&out){
 if(index>=lib.offsets.size())return false;uint32_t off=lib.offsets[index];
 if(off<lib.wilHeader+1024u||uint64_t(off)+lib.recordSize>lib.wilSize)return false;
 std::ifstream wil(lib.wilPath,std::ios::binary);if(!wil.good())return false;
 unsigned char info[12]{};if(!readAt(wil,off,info,lib.recordSize))return false;
 int w=I16(info),h=I16(info+2),px=I16(info+4),py=I16(info+6);
 if(w<=0||h<=0||w>2048||h>2048)return false;
 uint64_t next=lib.wilSize;
 // WIX offsets are an index table, not a promise that every frame offset is
 // monotonically ordered by frame number. Bound a frame by the nearest
 // greater valid offset across the complete table.
 for(uint32_t candidate:lib.offsets){
  if(candidate>off&&uint64_t(candidate)<next)next=candidate;
 }
 if(next<uint64_t(off)+lib.recordSize)return false;
 const uint64_t available=next-uint64_t(off)-lib.recordSize;
 const uint64_t tightStride=uint64_t(w)*lib.bytesPerPixel;
 const uint64_t alignedStride=(tightStride+3u)&~uint64_t(3u);
 const uint64_t tightBytes=tightStride*uint64_t(h);
 const uint64_t alignedBytes=alignedStride*uint64_t(h);
 uint32_t stride=0;
 if(available>=alignedBytes)stride=uint32_t(alignedStride);
 else if(available>=tightBytes)stride=uint32_t(tightStride);
 else return false;
 uint64_t bytes=uint64_t(stride)*uint64_t(h);
 std::vector<unsigned char> indexed(static_cast<size_t>(bytes));
 if(!readAt(wil,uint64_t(off)+lib.recordSize,indexed.data(),indexed.size()))return false;
 out=Frame{};out.w=w;out.h=h;out.px=px;out.py=py;out.sourceIndex=index;out.rgba.resize(size_t(w)*size_t(h)*4u);
 for(int y=0;y<h;y++)for(int x=0;x<w;x++){
  size_t src=size_t(h-1-y)*stride+size_t(x)*lib.bytesPerPixel;
  size_t dst=(size_t(y)*size_t(w)+size_t(x))*4u;
  if(lib.bytesPerPixel==1){
   unsigned char pi=indexed[src];size_t c=size_t(pi)*4u;
   out.rgba[dst]=lib.palette[c+2];out.rgba[dst+1]=lib.palette[c+1];out.rgba[dst+2]=lib.palette[c];out.rgba[dst+3]=pi==0?0:255;
  }else{
   uint16_t value=U16(indexed.data()+src);
   if(value==0){out.rgba[dst]=out.rgba[dst+1]=out.rgba[dst+2]=out.rgba[dst+3]=0;}
   else{
    int r5=(value>>11)&31,g6=(value>>5)&63,b5=value&31;
    out.rgba[dst]=static_cast<unsigned char>((r5<<3)|(r5>>2));
    out.rgba[dst+1]=static_cast<unsigned char>((g6<<2)|(g6>>4));
    out.rgba[dst+2]=static_cast<unsigned char>((b5<<3)|(b5>>2));
    out.rgba[dst+3]=255;
   }
  }
 }
 return true;
}

bool loadMapScene(){
 std::string path,preferred;
 if(findNamedFile(resourceRoot,"0.map",0,preferred))path=preferred;
 else if(!findFirstMapFile(resourceRoot,0,path))return false;
 std::ifstream f(path,std::ios::binary);if(!f.good())return false;
 f.seekg(0,std::ios::end);uint64_t size=uint64_t(f.tellg());
 if(size<52||size>128ull*1024ull*1024ull)return false;
 std::vector<unsigned char> bytes(static_cast<size_t>(size));if(!readAt(f,0,bytes.data(),bytes.size()))return false;
 int width=U16(bytes.data()),height=U16(bytes.data()+2);
 if(width<1||height<1||width>2048||height>2048)return false;
 uint64_t cells=uint64_t(width)*uint64_t(height),payload=size-52;if(payload%cells!=0)return false;
 int stride=int(payload/cells);if(stride!=12)return false;
 mapScene=MapScene{};mapScene.width=width;mapScene.height=height;mapScene.stride=stride;mapScene.path=path;mapScene.cells.resize(size_t(cells));
 size_t off=52;
 for(int x=0;x<width;x++)for(int y=0;y<height;y++){
  uint16_t rb=U16(bytes.data()+off),rm=U16(bytes.data()+off+2),rf=U16(bytes.data()+off+4);MapCell c;
  auto imageIndex=[](uint16_t raw){int n=int(raw&0x7fffu);return n>0?n-1:-1;};
  c.back=imageIndex(rb);c.middle=imageIndex(rm);c.front=imageIndex(rf);
  c.doorIndex=int(bytes[off+6]);c.doorOffset=int(bytes[off+7]);
  c.animationFrames=int(bytes[off+8]&0x7fu);c.blend=(bytes[off+8]&0x80u)!=0;c.animationTick=int(bytes[off+9]);
  c.frontArea=int(bytes[off+10]);c.light=int(bytes[off+11]);
  const bool closedDoor=(c.doorIndex&0x80)!=0&&(c.doorOffset&0x80)==0;
  c.blocked=((rb&0x8000u)!=0)||((rf&0x8000u)!=0)||closedDoor;
  mapScene.cells[size_t(x)*size_t(height)+size_t(y)]=c;off+=size_t(stride);
 }
 // Never spawn at the geometric map center blindly: that tile can be inside a
 // wall/building. Prefer the nearest walkable ground tile with no tall front
 // object on it; retain the real foreground layers for normal occlusion.
 const int centerX=width/2,centerY=height/2;
 int bestX=-1,bestY=-1,bestScore=std::numeric_limits<int>::max();
 for(int y=0;y<height;y++)for(int x=0;x<width;x++){
  const MapCell* candidate=mapScene.at(x,y);
  if(!candidate||candidate->blocked||candidate->back<0)continue;
  const int distance=std::abs(x-centerX)+std::abs(y-centerY);
  const int score=distance*100+(candidate->front>=0?20:0)+(candidate->middle>=0?5:0);
  if(score<bestScore){bestScore=score;bestX=x;bestY=y;}
 }
 if(bestX<0){
  LOGE("Map has no walkable ground tile with a background layer: %s",path.c_str());
  mapScene=MapScene{};return false;
 }
 worldTileX=bestX;worldTileY=bestY;walking=false;walkProgress=0.0;mapLoaded=true;sceneClock=std::chrono::steady_clock::now();
 const MapCell*spawn=mapScene.at(bestX,bestY);
 LOGI("Map spawn relocated: center=(%d,%d) spawn=(%d,%d) distance=%d back=%d middle=%d front=%d blocked=%d",
      centerX,centerY,bestX,bestY,bestScore/100,spawn?spawn->back:-1,spawn?spawn->middle:-1,spawn?spawn->front:-1,spawn?int(spawn->blocked):1);
 LOGI("Map scene loaded: %s %dx%d (%d-byte cells)",path.c_str(),width,height,stride);return true;
}
std::string objectLibraryName(int area){if(area<0||area>14)area=0;if(area==0)return "Objects";return "Objects"+std::to_string(area+1);}
GLuint mapTexture(const std::string&libraryName,int index,MapTexture&meta){
 if(index<0)return 0;const std::string key=libraryName+":"+std::to_string(index);
 auto cached=mapTextureCache.find(key);if(cached!=mapTextureCache.end()){++mapTextureHits;mapTextureLru.remove(key);mapTextureLru.push_front(key);meta=cached->second;return meta.id;}
 ++mapTextureMisses;
 requestMapDecode(libraryName,index,key);
 return 0;
}
void drawMapTexture(GLuint tex,float left,float top,float width,float height,bool additive=false){
 if(!tex||width<=0||height<=0)return;
 const float l=left*2.0f/screenW-1.0f,r=(left+width)*2.0f/screenW-1.0f,t=1.0f-top*2.0f/screenH,b=1.0f-(top+height)*2.0f/screenH;
 const GLfloat v[]={l,t,0,0,r,t,1,0,l,b,0,1,r,b,1,1};
 glUseProgram(textureProgram);glActiveTexture(GL_TEXTURE0);glBindTexture(GL_TEXTURE_2D,tex);glUniform1i(texSampler,0);
 glEnableVertexAttribArray(texPos);glEnableVertexAttribArray(texUv);
 glVertexAttribPointer(texPos,2,GL_FLOAT,GL_FALSE,4*sizeof(GLfloat),v);glVertexAttribPointer(texUv,2,GL_FLOAT,GL_FALSE,4*sizeof(GLfloat),v+2);
 glBlendFunc(GL_SRC_ALPHA,additive?GL_ONE:GL_ONE_MINUS_SRC_ALPHA);glDrawArrays(GL_TRIANGLE_STRIP,0,4);
 glBlendFunc(GL_SRC_ALPHA,GL_ONE_MINUS_SRC_ALPHA);glDisableVertexAttribArray(texPos);glDisableVertexAttribArray(texUv);glBindTexture(GL_TEXTURE_2D,0);
}
void drawMapCellLayer(const std::string&libName,int index,float left,float top,float scale,bool bottomAlign){
 if(index<0)return;MapTexture m;GLuint tex=mapTexture(libName,index,m);if(!tex)return;
 float y=bottomAlign?top+32.0f*scale-float(m.h)*scale:top;
 drawMapTexture(tex,left,y,float(m.w)*scale,float(m.h)*scale,false);
}

bool decodeHuman(const std::string&path){
 size_t dot=path.find_last_of('.');std::string stem=dot==std::string::npos?path:path.substr(0,dot);
 std::string wixPath=stem+".WIX";struct stat st{};
 if(stat(wixPath.c_str(),&st)!=0){wixPath=stem+".wix";}
 MapLibrary library;
 if(!loadWilLibraryFiles(path,wixPath,library)){statusText="Hum WIL/WIX format or paired index validation failed";return false;}
 const uint32_t count=uint32_t(library.offsets.size());
 // Action/direction addressing follows Actor.pas: stand 0.., walk 64.., run 128..
 std::vector<uint32_t> wanted;
 for(uint32_t dir=0;dir<8;dir++)for(uint32_t f=0;f<4;f++)wanted.push_back(dir*8+f);
 for(uint32_t dir=0;dir<8;dir++)for(uint32_t f=0;f<6;f++)wanted.push_back(64+dir*8+f);
 // Run is a separate official HA action group, not a faster playback of Walk.
 for(uint32_t dir=0;dir<8;dir++)for(uint32_t f=0;f<6;f++)wanted.push_back(128+dir*8+f);

 frames.clear();frameSlot.clear();
 for(uint32_t idx:wanted){
  if(idx>=count)continue;
  Frame frame;if(!decodeMapFrame(library,idx,frame))continue;
  frameSlot[idx]=frames.size();frames.push_back(std::move(frame));
 }
 int standCount=0,walkCount=0,runCount=0;
 for(uint32_t dir=0;dir<8;dir++){
  for(uint32_t f=0;f<4;f++)if(frameSlot.count(dir*8+f))standCount++;
  for(uint32_t f=0;f<6;f++){
   if(frameSlot.count(64+dir*8+f))walkCount++;
   if(frameSlot.count(128+dir*8+f))runCount++;
  }
 }
 if(standCount<32){statusText="Only "+std::to_string(standCount)+"/32 directional stand frames decoded";return false;}
 if(walkCount<48||runCount<48){
  statusText="Actor actions incomplete: stand "+std::to_string(standCount)+"/32 walk "+std::to_string(walkCount)+"/48 run "+std::to_string(runCount)+"/48";
  LOGI("%s",statusText.c_str());
 }else statusText="Decoded official 8-way stand, walk and run action groups";
 LOGI("%s: %s",statusText.c_str(),path.c_str());return true;
}
void uploadHumanTextureBatch(){
 if(!humanDecodeReady.load(std::memory_order_acquire)||frames.empty()||texturesReady)return;
 if(textures.empty())textures.assign(frames.size(),0);
 int uploaded=0;
 while(humanUploadCursor<frames.size()&&uploaded<2){
  const size_t i=humanUploadCursor++;
  GLuint tex=0;glGenTextures(1,&tex);if(!tex)continue;
  glBindTexture(GL_TEXTURE_2D,tex);
  glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
  glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_NEAREST);
  glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);
  glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
  glPixelStorei(GL_UNPACK_ALIGNMENT,1);
  glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA,frames[i].w,frames[i].h,0,GL_RGBA,GL_UNSIGNED_BYTE,frames[i].rgba.data());
  textures[i]=tex;++uploaded;
 }
 glBindTexture(GL_TEXTURE_2D,0);
 if(humanUploadCursor>=frames.size()){
  texturesReady=true;standClock=walkClock=std::chrono::steady_clock::now();
  LOGI("Actor textures uploaded incrementally: %zu frames",frames.size());
 }
}
int directionIndex(int dx,int dy){
 if(dx==0&&dy<0)return 0;if(dx>0&&dy<0)return 1;if(dx>0&&dy==0)return 2;
 if(dx>0&&dy>0)return 3;if(dx==0&&dy>0)return 4;if(dx<0&&dy>0)return 5;
 if(dx<0&&dy==0)return 6;return 7;
}
bool canMoveTo(int x,int y){
 if(!mapLoaded)return true;
 const MapCell*cell=mapScene.at(x,y);
 return cell!=nullptr&&!cell->blocked;
}
void beginStep(std::chrono::steady_clock::time_point now){
 // Match the official HA action table: 6 frames at 90ms for walk,
 // 6 frames at 120ms for run. SM_RUN advances two map cells per action.
 activeRun=runMode;activeFrameMs=activeRun?120:90;activeMoveTiles=activeRun?2:1;
 activeStepMs=6*activeFrameMs;
 direction=requestedDirection;
 static const int dx[8]={0,1,1,1,0,-1,-1,-1};
 static const int dy[8]={-1,-1,0,1,1,1,0,-1};
 stepDx=dx[direction];stepDy=dy[direction];stepTiles=activeMoveTiles;
 // Official TPlayScene.CanRun checks both the intermediate and destination tiles.
 const int nextX=int(worldTileX)+stepDx,nextY=int(worldTileY)+stepDy;
 if(!canMoveTo(nextX,nextY)||(activeRun&&!canMoveTo(nextX+stepDx,nextY+stepDy))){walking=false;walkProgress=0.0;return;}
 walkFrame=0;walkProgress=0.0;walking=true;walkClock=now;
}
void updateActor(std::chrono::steady_clock::time_point now){
 if(moveRequested&&!walking)beginStep(now);
 // Carry the exact step boundary forward instead of restarting the clock at the
 // render timestamp. This removes the small pause that accumulated between tiles.
 int completed=0;
 while(walking && completed<4){
  const double elapsed=std::chrono::duration<double,std::milli>(now-walkClock).count();
  const double stepMs=double(activeStepMs);
  if(elapsed<stepMs){
   // One authoritative action phase drives BOTH the sprite frame and world
   // displacement. This follows the original Actor.pas human action table:
   // HA.ActWalk = 6 frames x 90ms / 1 tile; HA.ActRun = 6 x 120ms / 2 tiles.
   // Derive movement from the same frame phase instead of maintaining a
   // separately calculated camera progress value.
   const double framePhase=std::clamp(elapsed/double(activeFrameMs),0.0,6.0);
   const int frameIndex=std::min(5,int(framePhase));
   const double frameFraction=std::clamp(framePhase-double(frameIndex),0.0,1.0);
   walkFrame=frameIndex;
   walkProgress=(double(frameIndex)+frameFraction)/6.0;
   break;
  }
  worldTileX+=stepDx*stepTiles;worldTileY+=stepDy*stepTiles;
  walking=false;walkProgress=0.0;walkFrame=0;
  walkClock+=std::chrono::milliseconds(activeStepMs);
  completed++;
  if(moveRequested)beginStep(walkClock);
 }
 if(!walking && now-standClock>=std::chrono::milliseconds(200)){
  const auto ticks=std::chrono::duration_cast<std::chrono::milliseconds>(now-standClock).count()/200;
  standFrame=(standFrame+int(ticks))%4;
  standClock+=std::chrono::milliseconds(ticks*200);
 }
}
void drawRectPx(float l,float t,float r,float b,float cr,float cg,float cb,float a){
 const float nl=l*2.0f/screenW-1.0f, nr=r*2.0f/screenW-1.0f;
 const float nt=1.0f-t*2.0f/screenH, nb=1.0f-b*2.0f/screenH;
 drawRect(nl,nb,nr,nt,cr,cg,cb,a);
}
void drawSceneGrid(){
 // Full-screen adaptive camera: zoom=1 preserves a 600-world-pixel vertical field.
 // Wider phone aspect ratios reveal more world columns rather than stretching assets.
 drawRect(-1.0f,-1.0f,1.0f,1.0f,.045f,.062f,.055f,1.0f);
 const float s=worldToScreenScale(),tileW=48.0f*s,tileH=32.0f*s;
 const double worldX=double(worldTileX)*48.0+(walking?double(stepDx*48.0*stepTiles*walkProgress):0.0);
 const double worldY=double(worldTileY)*32.0+(walking?double(stepDy*32.0*stepTiles*walkProgress):0.0);
 const float ox=float(std::fmod(double(screenW)*.5-worldX*s,double(tileW)));
 const float oy=float(std::fmod(double(screenH)*.5-worldY*s,double(tileH)));
 for(float x=ox;x<float(screenW);x+=tileW)drawRectPx(x,0.0f,x+std::max(1.0f,s),float(screenH),.09f,.12f,.10f,.8f);
 for(float y=oy;y<float(screenH);y+=tileH)drawRectPx(0.0f,y,float(screenW),y+std::max(1.0f,s),.09f,.12f,.10f,.8f);
}
void drawActor(){
 if(textures.empty())return;
 const uint32_t frameIndex=walking?(movementActionStart()+uint32_t(direction)*8u+uint32_t(walkFrame)):(uint32_t(direction)*8u+uint32_t(standFrame));
 auto it=frameSlot.find(frameIndex);if(it==frameSlot.end())return;
 size_t slot=it->second;if(slot>=textures.size()||textures[slot]==0)return;
 const Frame&f=frames[slot];const float s=worldToScreenScale();
 // Preserve source frame aspect and anchor. Only camera zoom changes world-to-screen scale.
 const float left=float(screenW)*.5f-f.px*s,top=float(screenH)*.5f-f.py*s;
 const float right=left+f.w*s,bottom=top+f.h*s;
 const float l=left*2.0f/screenW-1.0f,r=right*2.0f/screenW-1.0f;
 const float t=1.0f-top*2.0f/screenH,b=1.0f-bottom*2.0f/screenH;
 const GLfloat v[]={l,t,0,0,r,t,1,0,l,b,0,1,r,b,1,1};
 glUseProgram(textureProgram);glActiveTexture(GL_TEXTURE0);glBindTexture(GL_TEXTURE_2D,textures[slot]);glUniform1i(texSampler,0);
 glEnableVertexAttribArray(texPos);glEnableVertexAttribArray(texUv);
 glVertexAttribPointer(texPos,2,GL_FLOAT,GL_FALSE,4*sizeof(GLfloat),v);glVertexAttribPointer(texUv,2,GL_FLOAT,GL_FALSE,4*sizeof(GLfloat),v+2);
 glDrawArrays(GL_TRIANGLE_STRIP,0,4);glDisableVertexAttribArray(texPos);glDisableVertexAttribArray(texUv);glBindTexture(GL_TEXTURE_2D,0);
}

// Match TActor.Shift's logical row hand-off for depth sorting. The original
// client switches the actor's logical map row at direction-specific frame
// boundaries while the pixel offset continues smoothly. This is important
// for diagonal/downward movement around tall foreground objects.
int actorDepthRow(){
 if(!walking)return int(worldTileY);
 constexpr int frameCount=6;
 const int cur=std::clamp(walkFrame,0,frameCount);
 const int targetY=int(worldTileY)+stepDy*stepTiles;
 int v=0;
 bool addToTarget=false;
 switch(direction){
  case 0: addToTarget=true; break;                    // DR_UP
  case 1: v=2;addToTarget=true;break;                 // DR_UPRIGHT
  case 3: v=2;break;                                 // DR_DOWNRIGHT
  case 4: v=1;break;                                 // DR_DOWN
  case 5: v=2;break;                                 // DR_DOWNLEFT
  case 7: v=2;addToTarget=true;break;                // DR_UPLEFT
  default:return targetY;                            // DR_LEFT / DR_RIGHT
 }
 // Delphi Round uses ties-to-even; nearbyint preserves that behavior.
 const int numerator=frameCount-cur+(addToTarget?v:-v);
 const int ss=int(std::nearbyint(double(numerator)/double(frameCount)))*stepTiles;
 return addToTarget?targetY+ss:targetY-ss;
}

void drawMapScene(){
 if(!mapLoaded||mapScene.width<=0||mapScene.height<=0){drawSceneGrid();drawActor();return;}
 const float s=worldToScreenScale(),tileW=48.0f*s,tileH=32.0f*s;
 const double px=double(worldTileX)+(walking?double(stepDx*stepTiles)*walkProgress:0.0);
 const double py=double(worldTileY)+(walking?double(stepDy*stepTiles)*walkProgress:0.0);
 const int rx=int(screenW/tileW/2.0f)+2,ry=int(screenH/tileH/2.0f)+3;
 const int minX=std::max(0,int(std::floor(px))-rx),maxX=std::min(mapScene.width-1,int(std::floor(px))+rx);
 const int minY=std::max(0,int(std::floor(py))-ry),maxY=std::min(mapScene.height-1,int(std::floor(py))+ry);
 // Tall foreground objects are anchored on ground rows well below their visible
 // crowns. The official PlayScn renderer scans LONGHEIGHT_IMAGE (35) extra rows
 // past the viewport bottom so trees/walls can be drawn and depth-sorted.
 constexpr int LONGHEIGHT_IMAGE=35;
 const int frontMaxY=std::min(mapScene.height-1,maxY+LONGHEIGHT_IMAGE);
 auto sx=[&](int x){return float(screenW)*.5f+float(double(x)-px)*tileW;};
 auto sy=[&](int y){return float(screenH)*.5f+float(double(y)-py)*tileH;};
 for(int y=minY;y<=maxY;y++)for(int x=minX;x<=maxX;x++){
  const MapCell*c=mapScene.at(x,y);if(c&&c->back>=0&&(x&1)==0&&(y&1)==0)drawMapCellLayer("Tiles",c->back,sx(x),sy(y),s,false);
 }
 for(int y=minY;y<=maxY;y++)for(int x=minX;x<=maxX;x++){
  const MapCell*c=mapScene.at(x,y);if(!c||c->middle<0)continue;
  drawMapCellLayer("SmTiles",c->middle,sx(x),sy(y),s,true);
 }
 const int actorRow=actorDepthRow();bool actorDrawn=false;
 const auto now=std::chrono::steady_clock::now();
 const uint64_t counter=uint64_t(std::chrono::duration_cast<std::chrono::milliseconds>(now-sceneClock).count()/50);
 auto drawFrontCell=[&](int x,int y,const MapCell*c,bool smallPass){
  if(!c||c->front<0)return;
  int image=c->front;
  if(c->animationFrames>0){uint64_t div=uint64_t(c->animationTick+1),period=uint64_t(c->animationFrames)*div;image+=int((counter%period)/div);}
  // PlayScn.pas applies the open-door frame offset after animation selection.
  if((c->doorOffset&0x80)!=0&&(c->doorIndex&0x7f)>0)image+=(c->doorOffset&0x7f);
  const std::string lib=objectLibraryName(c->frontArea);MapTexture m;GLuint tex=mapTexture(lib,image,m);if(!tex)return;
  // Official PlayScn first draws opaque 48x32 tiles, then tall/alpha objects.
  if(smallPass){if(c->blend||m.w!=48||m.h!=32)return;}
  else if(!c->blend&&m.w==48&&m.h==32)return;
  float left=sx(x),top=sy(y);
  if(c->blend){left+=float(m.px-2)*s;top+=float(m.py-68)*s;}
  else top+=tileH-float(m.h)*s;
  drawMapTexture(tex,left,top,float(m.w)*s,float(m.h)*s,c->blend);
 };
 // Pass 1: all ordinary 48x32 front tiles, before moving actors. Include
 // the official extra foreground rows so objects anchored below the viewport
 // are not omitted while their upper portions should still be visible.
 for(int y=minY;y<=frontMaxY;y++)for(int x=minX;x<=maxX;x++)drawFrontCell(x,y,mapScene.at(x,y),true);
 // Pass 2: tall scenery and alpha/cached-offset objects, with actor row interleaving.
 for(int y=minY;y<=frontMaxY;y++){
  for(int x=minX;x<=maxX;x++)drawFrontCell(x,y,mapScene.at(x,y),false);
  if(!actorDrawn&&y==actorRow){drawActor();actorDrawn=true;}
 }
 if(!actorDrawn)drawActor();
}
}

extern "C" JNIEXPORT void JNICALL
Java_com_dongyimanhuang_engine_MainActivity_nativeSetResourceRoot(JNIEnv*env,jclass,jstring path){
 const char*p=env->GetStringUTFChars(path,nullptr);if(p){
  resourceRoot=p;env->ReleaseStringUTFChars(path,p);scanAttempted=false;mapLoadAttempted=false;mapLoaded=false;mapScene=MapScene{};
  mapLibraries.clear();mapTextureCache.clear();mapTextureLru.clear();mapTextureCacheBytes=0;
  mapTextureHits=mapTextureMisses=mapTextureEvictions=0;
  {std::lock_guard<std::mutex> lock(mapDecodeMutex);mapDecodeRequests.clear();mapDecodeResults.clear();mapDecodePending.clear();}
  frames.clear();frameSlot.clear();textures.clear();texturesReady=false;statusText="Scanning "+resourceRoot+"/data and Map";LOGI("%s",statusText.c_str());
 }
}
// Decode one original WIL/WIX UI frame for Android's native login/selection
// screens. The file reader and pixel decoder are shared with map/actor assets,
// so the UI does not introduce a second, incompatible WIL parser.
extern "C" JNIEXPORT jint JNICALL
Java_com_dongyimanhuang_engine_MainActivity_nativeGetWilImageCount(
    JNIEnv* env,jclass,jstring rootPath,jstring libraryName){
 const char*rootChars=env->GetStringUTFChars(rootPath,nullptr);
 const char*nameChars=env->GetStringUTFChars(libraryName,nullptr);
 if(!rootChars||!nameChars){
  if(rootChars)env->ReleaseStringUTFChars(rootPath,rootChars);
  if(nameChars)env->ReleaseStringUTFChars(libraryName,nameChars);
  return 0;
 }
 const std::string root(rootChars),name(nameChars);
 env->ReleaseStringUTFChars(rootPath,rootChars);
 env->ReleaseStringUTFChars(libraryName,nameChars);
 MapLibrary library;
 if(!loadMapLibraryFromRoot(root,name,library))return 0;
 return static_cast<jint>(std::min<size_t>(library.offsets.size(),static_cast<size_t>(std::numeric_limits<jint>::max())));
}

extern "C" JNIEXPORT jintArray JNICALL
Java_com_dongyimanhuang_engine_MainActivity_nativeGetWilIndexInfo(
    JNIEnv* env,jclass,jstring rootPath,jstring libraryName){
 const char*rootChars=env->GetStringUTFChars(rootPath,nullptr);
 const char*nameChars=env->GetStringUTFChars(libraryName,nullptr);
 if(!rootChars||!nameChars){
  if(rootChars)env->ReleaseStringUTFChars(rootPath,rootChars);
  if(nameChars)env->ReleaseStringUTFChars(libraryName,nameChars);
  return nullptr;
 }
 const std::string root(rootChars),name(nameChars);
 env->ReleaseStringUTFChars(rootPath,rootChars);
 env->ReleaseStringUTFChars(libraryName,nameChars);
 MapLibrary library;
 if(!loadMapLibraryFromRoot(root,name,library))return nullptr;
 std::ifstream wil(library.wilPath,std::ios::binary);
 if(!wil.good())return nullptr;
 // Each row: index, WIL byte offset, width, height, anchorX, anchorY, record size.
 const size_t count=library.offsets.size();
 if(count>1000000)return nullptr;
 // Bound JNI and TextView allocations on low-memory Android devices.
 static constexpr size_t MAX_INDEX_PREVIEW_ROWS=250;
 const size_t displayCount=std::min(count,MAX_INDEX_PREVIEW_ROWS);
 const jsize total=jsize(displayCount*7u);
 jintArray result=env->NewIntArray(total);
 if(!result)return nullptr;
 std::vector<jint> rows(static_cast<size_t>(total),0);
 for(size_t i=0;i<displayCount;i++){
  const uint32_t off=library.offsets[i];
  rows[i*7u]=jint(i);
  rows[i*7u+1]=jint(off);
  rows[i*7u+6]=jint(library.recordSize);
  if(off<library.wilHeader+1024u||uint64_t(off)+library.recordSize>library.wilSize)continue;
  unsigned char info[12]{};
  if(!readAt(wil,off,info,library.recordSize))continue;
  rows[i*7u+2]=jint(I16(info));
  rows[i*7u+3]=jint(I16(info+2));
  rows[i*7u+4]=jint(I16(info+4));
  rows[i*7u+5]=jint(I16(info+6));
 }
 env->SetIntArrayRegion(result,0,total,rows.data());
 return result;
}

extern "C" JNIEXPORT jintArray JNICALL
Java_com_dongyimanhuang_engine_MainActivity_nativeDecodeWilImage(
    JNIEnv* env,jclass,jstring rootPath,jstring libraryName,jint imageIndex){
 const char*rootChars=env->GetStringUTFChars(rootPath,nullptr);
 const char*nameChars=env->GetStringUTFChars(libraryName,nullptr);
 if(!rootChars||!nameChars){
  if(rootChars)env->ReleaseStringUTFChars(rootPath,rootChars);
  if(nameChars)env->ReleaseStringUTFChars(libraryName,nameChars);
  return nullptr;
 }
 const std::string root(rootChars),name(nameChars);
 env->ReleaseStringUTFChars(rootPath,rootChars);
 env->ReleaseStringUTFChars(libraryName,nameChars);
 if(imageIndex<0)return nullptr;
 MapLibrary library;
 if(!loadMapLibraryFromRoot(root,name,library))return nullptr;
 Frame frame;
 if(!decodeMapFrame(library,uint32_t(imageIndex),frame))return nullptr;
 const uint64_t pixelCount=uint64_t(frame.w)*uint64_t(frame.h);
 if(pixelCount==0||pixelCount>4ull*1024ull*1024ull)return nullptr;
 const jsize count=jsize(pixelCount+2ull);
 jintArray result=env->NewIntArray(count);
 if(!result)return nullptr;
 std::vector<jint> packed(static_cast<size_t>(count));
 packed[0]=frame.w;packed[1]=frame.h;
 for(size_t i=0;i<size_t(pixelCount);++i){
  const size_t p=i*4u;
  packed[i+2]=(jint(frame.rgba[p+3])<<24)|
              (jint(frame.rgba[p])<<16)|
              (jint(frame.rgba[p+1])<<8)|
               jint(frame.rgba[p+2]);
 }
 env->SetIntArrayRegion(result,0,count,packed.data());
 return result;
}

extern "C" JNIEXPORT void JNICALL
Java_com_dongyimanhuang_engine_MainActivity_nativeSetMovementMode(JNIEnv*,jclass,jint mode){
 runMode=(mode==1);LOGI("Movement mode: %s",runMode?"RUN":"WALK");
}
extern "C" JNIEXPORT void JNICALL
Java_com_dongyimanhuang_engine_MainActivity_nativeSetCameraZoom(JNIEnv*,jclass,jfloat zoom){
 cameraZoom=std::clamp(float(zoom),0.60f,2.00f);
 LOGI("Camera zoom %.2f; world scale %.3f px",cameraZoom,worldToScreenScale());
}
extern "C" JNIEXPORT void JNICALL
Java_com_dongyimanhuang_engine_MainActivity_nativeSetMoveVector(JNIEnv*,jclass,jfloat x,jfloat y){
 const int dx=(x>0.35f)?1:((x<-.35f)?-1:0),dy=(y>0.35f)?1:((y<-.35f)?-1:0);
 moveRequested=(dx!=0||dy!=0);if(moveRequested)requestedDirection=directionIndex(dx,dy);
}
extern "C" JNIEXPORT void JNICALL
Java_com_dongyimanhuang_engine_MainActivity_nativeSurfaceCreated(JNIEnv*,jclass){
 startMapDecodeWorker();
 const char*sv="attribute vec2 aPosition;void main(){gl_Position=vec4(aPosition,0.,1.);}";
 const char*sf="precision mediump float;uniform vec4 uColor;void main(){gl_FragColor=uColor;}";
 const char*tv="attribute vec2 aPosition;attribute vec2 aUv;varying vec2 vUv;void main(){gl_Position=vec4(aPosition,0.,1.);vUv=aUv;}";
 const char*tf="precision mediump float;varying vec2 vUv;uniform sampler2D uTexture;void main(){gl_FragColor=texture2D(uTexture,vUv);}";
 solidProgram=program(sv,sf);textureProgram=program(tv,tf);
 solidPos=glGetAttribLocation(solidProgram,"aPosition");solidColor=glGetUniformLocation(solidProgram,"uColor");
 texPos=glGetAttribLocation(textureProgram,"aPosition");texUv=glGetAttribLocation(textureProgram,"aUv");texSampler=glGetUniformLocation(textureProgram,"uTexture");
 textures.clear();texturesReady=false;humanUploadCursor=0;mapTextureCache.clear();mapTextureLru.clear();mapTextureCacheBytes=0;mapTextureHits=mapTextureMisses=mapTextureEvictions=0;glDisable(GL_DEPTH_TEST);glEnable(GL_BLEND);glBlendFunc(GL_SRC_ALPHA,GL_ONE_MINUS_SRC_ALPHA);LOGI("GLES2 adaptive full-screen camera viewport ready");
}
extern "C" JNIEXPORT void JNICALL
Java_com_dongyimanhuang_engine_MainActivity_nativeSurfaceChanged(JNIEnv*,jclass,jint w,jint h){screenW=std::max(1,int(w));screenH=std::max(1,int(h));glViewport(0,0,screenW,screenH);}
extern "C" JNIEXPORT void JNICALL
Java_com_dongyimanhuang_engine_MainActivity_nativeRenderFrame(JNIEnv*,jclass){
 glClearColor(.02f,.025f,.022f,1);glClear(GL_COLOR_BUFFER_BIT);
 uploadOneDecodedMapTexture();
 if(!scanAttempted&&!resourceRoot.empty()){
  scanAttempted=true;std::string p;
  if(findHum(resourceRoot+"/data",0,p)||findHum(resourceRoot,0,p)){
   if(!humanDecodeStarted.exchange(true)){
    LOGI("Actor decode worker started: %s",p.c_str());
    std::thread([p](){bool ok=decodeHuman(p);humanDecodeReady.store(true,std::memory_order_release);LOGI("Actor decode worker finished: success=%d",ok?1:0);}).detach();
   }
  }else{statusText="Hum.wil not found below "+resourceRoot;LOGE("%s",statusText.c_str());}
 }
 if(!mapLoadAttempted&&!resourceRoot.empty()){mapLoadAttempted=true;if(!loadMapScene())LOGE("No compatible classic MAP file found below %s",resourceRoot.c_str());}
 uploadHumanTextureBatch();
 updateActor(std::chrono::steady_clock::now());
 if(mapLoaded)drawMapScene();else{drawSceneGrid();drawActor();}
}
