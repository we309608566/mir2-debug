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
struct MapLibrary { std::string wilPath; uint64_t wilSize=0; uint32_t wilHeader=0,wixHeader=0,recordSize=0; std::vector<uint32_t> offsets; std::array<unsigned char,1024> palette{}; };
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
std::chrono::steady_clock::time_point sceneClock{};
int direction=4, standFrame=0, walkFrame=0;
bool moveRequested=false, walking=false, runMode=false;
int requestedDirection=4, stepDx=0, stepDy=1, stepTiles=1;
int64_t worldTileX=0, worldTileY=0;
std::chrono::steady_clock::time_point standClock{}, walkClock{};
double walkProgress=0.0;
int activeStepMs=540, activeFrameMs=90, activeMoveTiles=1;
bool activeRun=false;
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
bool validLayout(std::ifstream&wil,std::ifstream&wix,uint64_t ws,uint64_t xs,const unsigned char*header,uint32_t count,bool modern){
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
  uint64_t stride=uint64_t((w+3)/4*4);if(uint64_t(off)+rs+stride*h>ws)return false;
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
bool loadMapLibrary(const std::string&base,MapLibrary&lib){
 std::string wilPath,wixPath;
 if(!findNamedFile(resourceRoot,base+".wil",0,wilPath)||!findNamedFile(resourceRoot,base+".wix",0,wixPath))return false;
 std::ifstream wil(wilPath,std::ios::binary),wix(wixPath,std::ios::binary);
 if(!wil.good()||!wix.good())return false;
 wil.seekg(0,std::ios::end);uint64_t ws=uint64_t(wil.tellg());wix.seekg(0,std::ios::end);uint64_t xs=uint64_t(wix.tellg());
 unsigned char header[60]{};if(ws<56+1024||xs<48||!readAt(wil,0,header,60))return false;
 uint32_t count=U32(header+44);if(!count||count>1000000)return false;
 bool modern=validLayout(wil,wix,ws,xs,header,count,true),legacy=validLayout(wil,wix,ws,xs,header,count,false);
 if(modern==legacy)return false;
 const uint32_t wh=modern?60u:56u,xh=modern?52u:48u,rs=modern?12u:8u;
 unsigned char ixHeader[52]{};if(!readAt(wix,0,ixHeader,xh))return false;
 uint32_t indexCount=U32(ixHeader+44);
 if(indexCount<count||uint64_t(xh)+uint64_t(indexCount)*4u>xs)return false;
 lib=MapLibrary{};lib.wilPath=wilPath;lib.wilSize=ws;lib.wilHeader=wh;lib.wixHeader=xh;lib.recordSize=rs;lib.offsets.resize(indexCount);
 if(!readAt(wil,wh,lib.palette.data(),lib.palette.size()))return false;
 for(uint32_t i=0;i<indexCount;i++){unsigned char b[4]{};if(!readAt(wix,uint64_t(xh)+uint64_t(i)*4u,b,4))return false;lib.offsets[i]=U32(b);}
 LOGI("Map library ready: %s (%u images)",base.c_str(),indexCount);return true;
}
bool decodeMapFrame(const MapLibrary&lib,uint32_t index,Frame&out){
 if(index>=lib.offsets.size())return false;uint32_t off=lib.offsets[index];
 if(!off||uint64_t(off)+lib.recordSize>lib.wilSize)return false;
 std::ifstream wil(lib.wilPath,std::ios::binary);if(!wil.good())return false;
 unsigned char info[12]{};if(!readAt(wil,off,info,lib.recordSize))return false;
 int w=I16(info),h=I16(info+2),px=I16(info+4),py=I16(info+6);
 if(w<=0||h<=0||w>2048||h>2048)return false;
 uint32_t stride=uint32_t((w+3)/4*4);uint64_t bytes=uint64_t(stride)*uint64_t(h);
 if(uint64_t(off)+lib.recordSize+bytes>lib.wilSize)return false;
 std::vector<unsigned char> indexed(static_cast<size_t>(bytes));
 if(!readAt(wil,uint64_t(off)+lib.recordSize,indexed.data(),indexed.size()))return false;
 out=Frame{};out.w=w;out.h=h;out.px=px;out.py=py;out.sourceIndex=index;out.rgba.resize(size_t(w)*size_t(h)*4u);
 for(int y=0;y<h;y++)for(int x=0;x<w;x++){
  unsigned char pi=indexed[size_t(h-1-y)*stride+size_t(x)];size_t d=(size_t(y)*size_t(w)+size_t(x))*4u,c=size_t(pi)*4u;
  out.rgba[d]=lib.palette[c+2];out.rgba[d+1]=lib.palette[c+1];out.rgba[d+2]=lib.palette[c];out.rgba[d+3]=pi==0?0:255;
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
 worldTileX=width/2;worldTileY=height/2;walking=false;walkProgress=0.0;mapLoaded=true;sceneClock=std::chrono::steady_clock::now();
 LOGI("Map scene loaded: %s %dx%d (%d-byte cells)",path.c_str(),width,height,stride);return true;
}
std::string objectLibraryName(int area){if(area<0||area>14)area=0;if(area==0)return "Objects";return "Objects"+std::to_string(area+1);}
GLuint mapTexture(const std::string&libraryName,int index,MapTexture&meta){
 if(index<0)return 0;const std::string key=libraryName+":"+std::to_string(index);
 auto cached=mapTextureCache.find(key);if(cached!=mapTextureCache.end()){meta=cached->second;return meta.id;}
 auto it=mapLibraries.find(libraryName);
 if(it==mapLibraries.end()){MapLibrary lib;if(!loadMapLibrary(libraryName,lib))return 0;it=mapLibraries.emplace(libraryName,std::move(lib)).first;}
 Frame frame;if(!decodeMapFrame(it->second,uint32_t(index),frame))return 0;
 GLuint tex=0;glGenTextures(1,&tex);if(!tex)return 0;glBindTexture(GL_TEXTURE_2D,tex);
 glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_NEAREST);
 glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
 glPixelStorei(GL_UNPACK_ALIGNMENT,1);glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA,frame.w,frame.h,0,GL_RGBA,GL_UNSIGNED_BYTE,frame.rgba.data());glBindTexture(GL_TEXTURE_2D,0);
 meta={tex,frame.w,frame.h,frame.px,frame.py};mapTextureCache.emplace(key,meta);return tex;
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
 std::ifstream wil(path,std::ios::binary),wix(stem+".WIX",std::ios::binary);
 if(!wix.good()){wix.clear();wix.open(stem+".wix",std::ios::binary);}
 if(!wil.good()||!wix.good()){statusText="Hum.wil/WIX pair missing";return false;}
 wil.seekg(0,std::ios::end);uint64_t ws=uint64_t(wil.tellg());wix.seekg(0,std::ios::end);uint64_t xs=uint64_t(wix.tellg());
 unsigned char h[60]{};if(ws<56+1024||!readAt(wil,0,h,60)){statusText="Invalid Hum.wil header";return false;}
 uint32_t count=U32(h+44);if(!count||count>1000000){statusText="Invalid Hum.wil image count";return false;}
 // Version selection is intentionally guarded by validating the complete paired WIL/WIX layout.
 bool modern=validLayout(wil,wix,ws,xs,h,count,true);
 bool legacy=validLayout(wil,wix,ws,xs,h,count,false);
 if(modern==legacy){statusText=modern?"Ambiguous WIL/WIX headers":"WIL/WIX header/index validation failed";return false;}
 uint32_t wh=modern?60:56,xh=modern?52:48,rs=modern?12:8;
 unsigned char palette[1024]{};if(!readAt(wil,wh,palette,sizeof(palette))){statusText="Palette read failed";return false;}

 // Human action addressing from the reference Actor.pas:
 // DR_* = 0..7; stand start=0, 4 frames, skip=4; walk start=64, 6 frames, skip=2.
 std::vector<uint32_t> wanted;
 for(uint32_t dir=0;dir<8;dir++)for(uint32_t f=0;f<4;f++)wanted.push_back(dir*8+f);
 for(uint32_t dir=0;dir<8;dir++)for(uint32_t f=0;f<6;f++)wanted.push_back(64+dir*8+f);
 for(uint32_t dir=0;dir<8;dir++)for(uint32_t f=0;f<6;f++)wanted.push_back(128+dir*8+f);
 frames.clear();frameSlot.clear();
 for(uint32_t idx:wanted){
  if(idx>=count)continue;
  unsigned char ob[4]{};if(!readAt(wix,xh+uint64_t(idx)*4,ob,4))continue;uint32_t off=U32(ob);if(!off)continue;
  unsigned char info[12]{};if(!readAt(wil,off,info,rs))continue;
  int w=I16(info),hh=I16(info+2),px=I16(info+4),py=I16(info+6);
  if(w<=0||hh<=0||w>2048||hh>2048)continue;
  uint32_t stride=uint32_t((w+3)/4*4);std::vector<unsigned char> indexed(size_t(stride)*hh);
  if(!readAt(wil,uint64_t(off)+rs,indexed.data(),indexed.size()))continue;
  Frame f;f.w=w;f.h=hh;f.px=px;f.py=py;f.sourceIndex=idx;f.rgba.resize(size_t(w)*hh*4);
  for(int y=0;y<hh;y++)for(int x=0;x<w;x++){
   unsigned char pi=indexed[size_t(hh-1-y)*stride+x];size_t d=(size_t(y)*w+x)*4,c=size_t(pi)*4;
   f.rgba[d]=palette[c+2];f.rgba[d+1]=palette[c+1];f.rgba[d+2]=palette[c];f.rgba[d+3]=pi==0?0:255;
  }
  frameSlot[idx]=frames.size();frames.push_back(std::move(f));
 }
 int standCount=0,walkCount=0,runCount=0;
 for(uint32_t dir=0;dir<8;dir++){
  for(uint32_t f=0;f<4;f++)if(frameSlot.count(dir*8+f))standCount++;
  for(uint32_t f=0;f<6;f++){if(frameSlot.count(64+dir*8+f))walkCount++;if(frameSlot.count(128+dir*8+f))runCount++;}
 }
 if(standCount<32){statusText="Only "+std::to_string(standCount)+"/32 directional stand frames decoded";return false;}
 if(walkCount<48||runCount<48){statusText="Stand OK; walk "+std::to_string(walkCount)+"/48; run "+std::to_string(runCount)+"/48";LOGI("%s",statusText.c_str());}
 else statusText="Decoded 8-way stand, walk and run frame sets";
 LOGI("%s: %s",statusText.c_str(),path.c_str());return true;
}
void uploadTextures(){
 if(frames.empty())return;textures.assign(frames.size(),0);glGenTextures(GLsizei(textures.size()),textures.data());
 for(size_t i=0;i<frames.size();i++){
  glBindTexture(GL_TEXTURE_2D,textures[i]);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_NEAREST);
  glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
  glPixelStorei(GL_UNPACK_ALIGNMENT,1);glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA,frames[i].w,frames[i].h,0,GL_RGBA,GL_UNSIGNED_BYTE,frames[i].rgba.data());
 }
 glBindTexture(GL_TEXTURE_2D,0);texturesReady=true;standClock=walkClock=std::chrono::steady_clock::now();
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
 activeRun=runMode;activeStepMs=activeRun?720:540;activeFrameMs=activeRun?120:90;activeMoveTiles=activeRun?2:1;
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
   walkProgress=std::clamp(elapsed/stepMs,0.0,1.0);
   walkFrame=int(elapsed/double(activeFrameMs))%6;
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
 size_t slot=it->second;if(slot>=textures.size())return;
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

void drawMapScene(){
 if(!mapLoaded||mapScene.width<=0||mapScene.height<=0){drawSceneGrid();drawActor();return;}
 const float s=worldToScreenScale(),tileW=48.0f*s,tileH=32.0f*s;
 const double px=double(worldTileX)+(walking?double(stepDx*stepTiles)*walkProgress:0.0);
 const double py=double(worldTileY)+(walking?double(stepDy*stepTiles)*walkProgress:0.0);
 const int rx=int(screenW/tileW/2.0f)+2,ry=int(screenH/tileH/2.0f)+3;
 const int minX=std::max(0,int(std::floor(px))-rx),maxX=std::min(mapScene.width-1,int(std::floor(px))+rx);
 const int minY=std::max(0,int(std::floor(py))-ry),maxY=std::min(mapScene.height-1,int(std::floor(py))+ry);
 auto sx=[&](int x){return float(screenW)*.5f+float(double(x)-px)*tileW;};
 auto sy=[&](int y){return float(screenH)*.5f+float(double(y)-py)*tileH;};
 for(int y=minY;y<=maxY;y++)for(int x=minX;x<=maxX;x++){
  const MapCell*c=mapScene.at(x,y);if(c&&c->back>=0&&(x&1)==0&&(y&1)==0)drawMapCellLayer("Tiles",c->back,sx(x),sy(y),s,false);
 }
 for(int y=minY;y<=maxY;y++)for(int x=minX;x<=maxX;x++){
  const MapCell*c=mapScene.at(x,y);if(!c||c->middle<0)continue;
  drawMapCellLayer("SmTiles",c->middle,sx(x),sy(y),s,true);
 }
 const int actorRow=int(std::floor(py+0.5));bool actorDrawn=false;
 const auto now=std::chrono::steady_clock::now();
 const uint64_t counter=uint64_t(std::chrono::duration_cast<std::chrono::milliseconds>(now-sceneClock).count()/50);
 for(int y=minY;y<=maxY;y++){
  for(int x=minX;x<=maxX;x++){
   const MapCell*c=mapScene.at(x,y);if(!c||c->front<0)continue;
   int image=c->front;
   if(c->animationFrames>0){uint64_t div=uint64_t(c->animationTick+1),period=uint64_t(c->animationFrames)*div;image+=int((counter%period)/div);}
   // PlayScn.pas applies the open-door frame offset after animation selection.
   if((c->doorOffset&0x80)!=0&&(c->doorIndex&0x7f)>0)image+=(c->doorOffset&0x7f);
   const std::string lib=objectLibraryName(c->frontArea);MapTexture m;GLuint tex=mapTexture(lib,image,m);if(!tex)continue;
   float left=sx(x),top=sy(y);
   if(c->blend){left+=float(m.px-2)*s;top+=float(m.py-68)*s;}
   else top+=tileH-float(m.h)*s;
   drawMapTexture(tex,left,top,float(m.w)*s,float(m.h)*s,c->blend);
  }
  if(!actorDrawn&&y==actorRow){drawActor();actorDrawn=true;}
 }
 if(!actorDrawn)drawActor();
}
}

extern "C" JNIEXPORT void JNICALL
Java_com_dongyimanhuang_engine_MainActivity_nativeSetResourceRoot(JNIEnv*env,jclass,jstring path){
 const char*p=env->GetStringUTFChars(path,nullptr);if(p){resourceRoot=p;env->ReleaseStringUTFChars(path,p);scanAttempted=false;mapLoadAttempted=false;mapLoaded=false;mapScene=MapScene{};mapLibraries.clear();mapTextureCache.clear();frames.clear();frameSlot.clear();textures.clear();texturesReady=false;statusText="Scanning "+resourceRoot+"/data and Map";LOGI("%s",statusText.c_str());}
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
 const char*sv="attribute vec2 aPosition;void main(){gl_Position=vec4(aPosition,0.,1.);}";
 const char*sf="precision mediump float;uniform vec4 uColor;void main(){gl_FragColor=uColor;}";
 const char*tv="attribute vec2 aPosition;attribute vec2 aUv;varying vec2 vUv;void main(){gl_Position=vec4(aPosition,0.,1.);vUv=aUv;}";
 const char*tf="precision mediump float;varying vec2 vUv;uniform sampler2D uTexture;void main(){gl_FragColor=texture2D(uTexture,vUv);}";
 solidProgram=program(sv,sf);textureProgram=program(tv,tf);
 solidPos=glGetAttribLocation(solidProgram,"aPosition");solidColor=glGetUniformLocation(solidProgram,"uColor");
 texPos=glGetAttribLocation(textureProgram,"aPosition");texUv=glGetAttribLocation(textureProgram,"aUv");texSampler=glGetUniformLocation(textureProgram,"uTexture");
 textures.clear();texturesReady=false;mapTextureCache.clear();glDisable(GL_DEPTH_TEST);glEnable(GL_BLEND);glBlendFunc(GL_SRC_ALPHA,GL_ONE_MINUS_SRC_ALPHA);LOGI("GLES2 adaptive full-screen camera viewport ready");
}
extern "C" JNIEXPORT void JNICALL
Java_com_dongyimanhuang_engine_MainActivity_nativeSurfaceChanged(JNIEnv*,jclass,jint w,jint h){screenW=std::max(1,int(w));screenH=std::max(1,int(h));glViewport(0,0,screenW,screenH);}
extern "C" JNIEXPORT void JNICALL
Java_com_dongyimanhuang_engine_MainActivity_nativeRenderFrame(JNIEnv*,jclass){
 glClearColor(.02f,.025f,.022f,1);glClear(GL_COLOR_BUFFER_BIT);
 if(!scanAttempted&&!resourceRoot.empty()){scanAttempted=true;std::string p;if(findHum(resourceRoot+"/data",0,p)||findHum(resourceRoot,0,p))decodeHuman(p);else{statusText="Hum.wil not found below "+resourceRoot;LOGE("%s",statusText.c_str());}}
 if(!mapLoadAttempted&&!resourceRoot.empty()){mapLoadAttempted=true;if(!loadMapScene())LOGE("No compatible classic MAP file found below %s",resourceRoot.c_str());}
 if(!texturesReady&&!frames.empty())uploadTextures();
 updateActor(std::chrono::steady_clock::now());
 if(mapLoaded)drawMapScene();else{drawSceneGrid();drawActor();}
}
