#include <jni.h>
#include "EngineCore.h"
#include "engine/assets/ResourceArchive.h"
#include "engine/assets/MapAsset.h"
#include "engine/core/EngineRuntime.h"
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
#include <atomic>
#include <mutex>
#include <string>
#include <sys/stat.h>
#include <unordered_map>
#include <utility>
#include <vector>

#define LOG_TAG "Mir2NativeEngine"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {
mir2::engine::EngineRuntime engineRuntime;
using Frame = mir2::assets::Frame;
using MapCell = mir2::assets::MapCell;
using MapScene = mir2::assets::MapScene;
using MapLibrary = mir2::assets::WilArchive;
using mir2::assets::loadWilLibraryFiles;
using mir2::assets::decodeWilImage;
struct HumanDecodeData {
 std::vector<Frame> frames;
 std::unordered_map<uint32_t,size_t> frameSlot;
 std::string summary;
};
struct MapSceneDecodeData {
 MapScene scene;
 int spawnX=-1,spawnY=-1;
};
class AndroidFlowScene final : public mir2::Scene {
public:
 AndroidFlowScene(int sceneId,const char* sceneName):sceneId_(sceneId),sceneName_(sceneName){
  if(sceneId_==1) buildLoginControlTree();
  if(sceneId_==2) buildServerSelectControlTree();
  if(sceneId_==3) buildCharacterSelectControlTree();
 }
 void onEnter() override { LOGI("ClientEngine scene enter: id=%d name=%s",sceneId_,sceneName_); }
 void onExit() override { LOGI("ClientEngine scene exit: id=%d name=%s",sceneId_,sceneName_); }
 void update(double deltaSeconds) override { elapsedSeconds_+=deltaSeconds; }
 void configureLoginPanel(float left,float top,float width,float height){
  if(!loginPanel_)return;
  loginPanel_->setBounds({left,top,width,height});
  if(account_)account_->setBounds({350.0f-left,258.0f-top,112.0f,16.0f});
  if(password_)password_->setBounds({350.0f-left,290.0f-top,112.0f,16.0f});
 }
 void configureLoginButton(int frame,float x,float y,float width,float height){
  if(sceneId_!=1||!loginPanel_)return;
  const std::string id="TLoginButton["+std::to_string(frame)+"]";
  auto button=std::make_unique<mir2::Control>(id);
  button->setSpriteFrame("Prguse",frame);
  button->setBounds({x-loginPanel_->bounds().x,y-loginPanel_->bounds().y,width,height});
  button->setFocusable(true);
  button->setOnPointerDown([](mir2::Vec2){return true;});
  button->setOnClick([](){});
  loginPanel_->addChild(std::move(button));
  LOGI("Native login control registered: %s bounds=(%.1f,%.1f %.1fx%.1f)",id.c_str(),x,y,width,height);
 }
 void configureServerPanel(float left,float top,float width,float height){
  if(!serverPanel_)return;
  serverPanel_->setBounds({left,top,width,height});
 }
 void configureServerButton(int index,float x,float y,float width,float height,bool visible){
  if(index<0||index>=static_cast<int>(serverButtons_.size())||!serverPanel_)return;
  auto* button=serverButtons_[static_cast<size_t>(index)];
  button->setBounds({x-serverPanel_->bounds().x,y-serverPanel_->bounds().y,width,height});
  button->setVisible(visible);
 }
 void configureServerClose(float x,float y,float width,float height){
  if(!serverClose_||!serverPanel_)return;
  serverClose_->setBounds({x-serverPanel_->bounds().x,y-serverPanel_->bounds().y,width,height});
 }
 void configureCharacterButton(int index,float x,float y,float width,float height){
  if(index<0||index>=static_cast<int>(characterButtons_.size()))return;
  characterButtons_[static_cast<size_t>(index)]->setBounds({x,y,width,height});
 }
private:
 void buildCharacterSelectControlTree(){
  static const char* ids[]={"TSelectChrButton:left","TSelectChrButton:right","TSelectChrButton:start","TSelectChrButton:create","TSelectChrButton:delete","TSelectChrButton:exit"};
  static const int frames[]={66,67,68,69,70,72};
  for(int i=0;i<6;++i){
   auto button=std::make_unique<mir2::Control>(ids[i]);
   button->setSpriteFrame("Prguse",frames[i]);
   button->setFocusable(true);
   button->setOnPointerDown([](mir2::Vec2){return true;});
   button->setOnClick([](){});
   characterButtons_.push_back(button.get());
   root().addChild(std::move(button));
  }
 }
 void buildServerSelectControlTree(){
  auto panel=std::make_unique<mir2::Window>("DSelServerDlg");
  panel->setModal(true);
  panel->setBounds({0,0,0,0});
  serverPanel_=panel.get();
  serverPanel_->setSpriteFrame("WMain",256);
  for(int i=0;i<6;++i){
   auto button=std::make_unique<mir2::Control>("DSServer"+std::to_string(i+1));
   button->setSpriteFrame(i==0?"WMain2":"WMain",i==0?2:79);
   button->setVisible(false);
   button->setFocusable(true);
   button->setOnPointerDown([](mir2::Vec2){return true;});
   button->setOnClick([](){});
   serverButtons_.push_back(button.get());
   serverPanel_->addChild(std::move(button));
  }
  auto close=std::make_unique<mir2::Control>("DSSrvClose");
  close->setSpriteFrame("WMain",64);
  close->setFocusable(true);
  close->setOnPointerDown([](mir2::Vec2){return true;});
  close->setOnClick([](){});
  serverClose_=close.get();
  serverPanel_->addChild(std::move(close));
  root().addChild(std::move(panel));
 }
 void buildLoginControlTree(){
  auto panel=std::make_unique<mir2::Window>("DLogin");
  panel->setModal(true);
  panel->setBounds({0,0,0,0});
  loginPanel_=panel.get();
  loginPanel_->setSpriteFrame("Prguse",60);
  auto account=std::make_unique<mir2::Control>("TAccountEdit");
  account->setFocusable(true);
  account->setBounds({0,0,0,0});
  account->setOnPointerDown([](mir2::Vec2){return true;});
  account_=account.get();
  auto password=std::make_unique<mir2::Control>("TPasswordEdit");
  password->setFocusable(true);
  password->setBounds({0,0,0,0});
  password->setOnPointerDown([](mir2::Vec2){return true;});
  password_=password.get();
  loginPanel_->addChild(std::move(account));
  loginPanel_->addChild(std::move(password));
  root().addChild(std::move(panel));
 }
 int sceneId_;
 const char* sceneName_;
 double elapsedSeconds_=0.0;
 mir2::Window* loginPanel_=nullptr;
 mir2::Control* account_=nullptr;
 mir2::Control* password_=nullptr;
 mir2::Window* serverPanel_=nullptr;
 std::vector<mir2::Control*> serverButtons_;
 mir2::Control* serverClose_=nullptr;
 std::vector<mir2::Control*> characterButtons_;
};
// Worker thread calls the decoder before its implementation below.

struct MapTexture { GLuint id=0; int w=0,h=0,px=0,py=0; };
mir2::GraphicsProgramSet graphicsPrograms;
constexpr int LOGICAL_WIDTH=800, LOGICAL_HEIGHT=600;
int screenW=LOGICAL_WIDTH, screenH=LOGICAL_HEIGHT;
int surfaceW=1, surfaceH=1;
float cameraZoom=1.0f;
float worldToScreenScale(){return cameraZoom;}
std::string resourceRoot, statusText="Waiting for /mir2/data/Hum.wil";
std::vector<Frame> frames;
std::vector<GLuint> textures;
std::unordered_map<uint32_t,size_t> frameSlot;
bool texturesReady=false, mapLoadAttempted=false, mapLoaded=false;
MapScene mapScene;
std::unordered_map<std::string,MapTexture> mapTextureCache;
std::list<std::string> mapTextureLru;
uint64_t mapTextureBytes=0;
void releaseGpuAssets(){
 if(!engineRuntime.gpuResources().releaseAll()){
  LOGE("GPU resource release rejected: caller is not the GL owner thread");
  return;
 }
 for(GLuint& texture:textures)texture=0;
 textures.clear();
 mapTextureCache.clear();mapTextureLru.clear();mapTextureBytes=0;
}
uint64_t mapDecodeCompleted=0,mapUploadCount=0;
static constexpr size_t MAP_TEXTURE_CACHE_LIMIT=384;
static constexpr uint64_t MAP_TEXTURE_CACHE_BYTES_LIMIT=64ull*1024ull*1024ull;
uint64_t mapTextureHits=0,mapTextureMisses=0,mapTextureEvictions=0;
std::chrono::steady_clock::time_point sceneClock{};
std::atomic<bool> humanDecodeStarted{false},humanDecodeReady{false};
std::atomic<uint64_t> resourceGeneration{0};
std::mutex humanAssetMutex;
size_t humanUploadCursor=0;
int direction=4, standFrame=0, walkFrame=0;
std::atomic<bool> moveRequested{false};
bool walking=false, runMode=false;
std::atomic<int> requestedDirection{4};
int stepDx=0, stepDy=1, stepTiles=1;
int64_t worldTileX=0, worldTileY=0;
std::chrono::steady_clock::time_point standClock{}, walkClock{};
double walkProgress=0.0;
int activeStepMs=540, activeFrameMs=90;
bool activeRun=false;
// Official Actor.pas routes both SM_WALK and SM_RUSH through ActWalk.
uint32_t movementActionStart(){return activeRun?128u:64u;}

uint16_t U16(const unsigned char*p){return static_cast<uint16_t>(p[0]|(uint16_t(p[1])<<8));}
int16_t I16(const unsigned char*p){return static_cast<int16_t>(U16(p));}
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
GLuint mapTexture(const std::string& libraryName,int index,MapTexture& meta);
void drawMapTexture(GLuint tex,float left,float top,float width,float height,bool additive);
void drawRect(float l,float t,float r,float b,float cr,float cg,float cb,float a){
 const GLfloat v[]={l,t,r,t,l,b,r,b};glUseProgram(graphicsPrograms.solid());glEnableVertexAttribArray(graphicsPrograms.solidPosition());
 glVertexAttribPointer(graphicsPrograms.solidPosition(),2,GL_FLOAT,GL_FALSE,0,v);glUniform4f(graphicsPrograms.solidColor(),cr,cg,cb,a);glDrawArrays(GL_TRIANGLE_STRIP,0,4);glDisableVertexAttribArray(graphicsPrograms.solidPosition());
}
void drawUiRenderCommands(){
 const auto commands=engineRuntime.clientEngine().renderCommands();
 const float scale=std::min(float(surfaceW)/float(LOGICAL_WIDTH),float(surfaceH)/float(LOGICAL_HEIGHT));
 const int viewportW=int(std::lround(float(LOGICAL_WIDTH)*scale));
 const int viewportH=int(std::lround(float(LOGICAL_HEIGHT)*scale));
 const int viewportX=(surfaceW-viewportW)/2, viewportY=(surfaceH-viewportH)/2;
 glEnable(GL_SCISSOR_TEST);
 for(const auto& command:commands){
  if(command.visual==mir2::UiVisualType::None)continue;
  const auto& clip=command.clip;
  const int sx=viewportX+int(std::floor(clip.x*scale));
  const int sy=viewportY+int(std::floor((float(LOGICAL_HEIGHT)-clip.y-clip.height)*scale));
  const int sw=std::max(0,int(std::ceil(clip.width*scale)));
  const int sh=std::max(0,int(std::ceil(clip.height*scale)));
  if(sw==0||sh==0)continue;
  glScissor(sx,sy,sw,sh);
  const auto& b=command.bounds;
  const float left=b.x*2.0f/float(LOGICAL_WIDTH)-1.0f;
  const float right=(b.x+b.width)*2.0f/float(LOGICAL_WIDTH)-1.0f;
  const float top=1.0f-b.y*2.0f/float(LOGICAL_HEIGHT);
  const float bottom=1.0f-(b.y+b.height)*2.0f/float(LOGICAL_HEIGHT);
  if(command.visual==mir2::UiVisualType::SolidRect){
   const float stateTint = command.state==mir2::ControlState::Pressed?0.72f:(command.state==mir2::ControlState::Disabled?0.42f:1.0f);
   drawRect(left,top,right,bottom,command.color.r*stateTint,command.color.g*stateTint,command.color.b*stateTint,command.color.a);
  }else if(command.visual==mir2::UiVisualType::SpriteFrame&&command.assetIndex>=0&&!command.assetLibrary.empty()){
   MapTexture sprite;
   const GLuint texture=mapTexture(command.assetLibrary,command.assetIndex,sprite);
   if(texture){
    const float x=b.x+float(sprite.px), y=b.y+float(sprite.py);
    const float w=b.width>0?b.width:float(sprite.w), h=b.height>0?b.height:float(sprite.h);
    drawMapTexture(texture,x,y,w,h,false);
   }
  }
 }
 glDisable(GL_SCISSOR_TEST);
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

bool loadMapLibraryFromRoot(const std::string&root,const std::string&base,MapLibrary&lib){
 std::string wilPath,wixPath;
 if(!findNamedFile(root,base+".wil",0,wilPath)||!findNamedFile(root,base+".wix",0,wixPath))return false;
 return loadWilLibraryFiles(wilPath,wixPath,lib);
}
void requestMapDecode(const std::string&libraryName,int index){
 if(index<0)return;
 mir2::engine::DecodeRequest request;
 request.generation=resourceGeneration.load(std::memory_order_acquire);
 request.key="map:"+libraryName+":"+std::to_string(index);
 const std::string root=resourceRoot;
 request.decodePayload=[root,libraryName,index]()->std::shared_ptr<void>{
  // Each scheduler worker retains one parsed library, never sharing mutable
  // archive state between workers or resource-root generations.
  thread_local std::string cachedKey;
  thread_local std::shared_ptr<MapLibrary> cachedLibrary;
  const std::string wanted=root+"|"+libraryName;
  if(!cachedLibrary||cachedKey!=wanted){
   auto library=std::make_shared<MapLibrary>();
   if(!loadMapLibraryFromRoot(root,libraryName,*library))return {};
   cachedLibrary=std::move(library);
   cachedKey=wanted;
  }
  auto frame=std::make_shared<Frame>();
  if(!decodeWilImage(*cachedLibrary,static_cast<uint32_t>(index),*frame))return {};
  return frame;
 };
 request.payloadSize=[](const std::shared_ptr<void>& payload)->size_t{
  auto frame=std::static_pointer_cast<Frame>(payload);
  return frame?frame->rgba.size():0;
 };
 if(!engineRuntime.decoder().submit(std::move(request))){
  // Queue saturation is expected under rapid camera movement; later frames retry.
 }
}
void uploadOneDecodedMapTexture(){
 mir2::engine::DecodeResult decoded;
 while(engineRuntime.decoder().tryPop(decoded)){
  if(decoded.key.rfind("map-scene:",0)==0){
   if(decoded.success&&decoded.payload){
    auto loaded=std::static_pointer_cast<MapSceneDecodeData>(decoded.payload);
    if(loaded){
     mapScene=std::move(loaded->scene);
     worldTileX=loaded->spawnX;worldTileY=loaded->spawnY;
     walking=false;walkProgress=0.0;mapLoaded=true;
     sceneClock=std::chrono::steady_clock::now();
     LOGI("Map scene loaded asynchronously: %s %dx%d (%d-byte cells)",
          mapScene.path.c_str(),mapScene.width,mapScene.height,mapScene.stride);
    }
   }else{
    LOGE("No compatible classic MAP file found below %s",resourceRoot.c_str());
   }
   continue;
  }
  if(decoded.key.rfind("human:",0)==0){
   if(decoded.success&&decoded.payload){
    auto human=std::static_pointer_cast<HumanDecodeData>(decoded.payload);
    if(human){
     std::lock_guard<std::mutex> lock(humanAssetMutex);
     frames=std::move(human->frames);frameSlot=std::move(human->frameSlot);
     textures.clear();humanUploadCursor=0;texturesReady=false;
     statusText=human->summary;
     humanDecodeReady.store(!frames.empty(),std::memory_order_release);
    }
   }else{LOGE("Human decode failed for scheduled request");}
   continue;
  }
  if(decoded.key.rfind("map:",0)!=0)continue;
  if(!decoded.success||!decoded.payload)continue;
  auto frame=std::static_pointer_cast<Frame>(decoded.payload);
  if(!frame||frame->rgba.empty())continue;
  GLuint tex=0;glGenTextures(1,&tex);if(!tex)return;
  glBindTexture(GL_TEXTURE_2D,tex);
  glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_NEAREST);
  glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
  glPixelStorei(GL_UNPACK_ALIGNMENT,1);
  glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA,frame->w,frame->h,0,GL_RGBA,GL_UNSIGNED_BYTE,frame->rgba.data());
  glBindTexture(GL_TEXTURE_2D,0);
  if(!engineRuntime.gpuResources().adoptTexture("map:"+decoded.key,tex)){
   glDeleteTextures(1,&tex);
   return;
  }
  MapTexture meta{tex,frame->w,frame->h,frame->px,frame->py};
  const std::string cacheKey=decoded.key.substr(4);
  mapTextureCache[cacheKey]=meta;mapTextureLru.push_front(cacheKey);
  mapTextureBytes+=uint64_t(frame->w)*uint64_t(frame->h)*4ull;
  ++mapUploadCount;++mapDecodeCompleted;
  // One GPU upload per frame keeps the render thread bounded.
  while((mapTextureCache.size()>MAP_TEXTURE_CACHE_LIMIT||mapTextureBytes>MAP_TEXTURE_CACHE_BYTES_LIMIT)&&!mapTextureLru.empty()){
   const std::string victim=mapTextureLru.back();mapTextureLru.pop_back();
   auto old=mapTextureCache.find(victim);if(old==mapTextureCache.end())continue;
   engineRuntime.gpuResources().eraseTexture("map:map:"+victim);
   const uint64_t victimBytes=uint64_t(old->second.w)*uint64_t(old->second.h)*4ull;
   mapTextureBytes=mapTextureBytes>victimBytes?mapTextureBytes-victimBytes:0;
   mapTextureCache.erase(old);++mapTextureEvictions;
  }
  break;
 }
}


std::string objectLibraryName(int area){if(area<0||area>14)area=0;if(area==0)return "Objects";return "Objects"+std::to_string(area+1);}
GLuint mapTexture(const std::string&libraryName,int index,MapTexture&meta){
 if(index<0)return 0;const std::string key=libraryName+":"+std::to_string(index);
 auto cached=mapTextureCache.find(key);if(cached!=mapTextureCache.end()){++mapTextureHits;mapTextureLru.remove(key);mapTextureLru.push_front(key);meta=cached->second;return meta.id;}
 ++mapTextureMisses;
 requestMapDecode(libraryName,index);
 return 0;
}
void drawMapTexture(GLuint tex,float left,float top,float width,float height,bool additive=false){
 if(!tex||width<=0||height<=0)return;
 const float l=left*2.0f/screenW-1.0f,r=(left+width)*2.0f/screenW-1.0f,t=1.0f-top*2.0f/screenH,b=1.0f-(top+height)*2.0f/screenH;
 const GLfloat v[]={l,t,0,0,r,t,1,0,l,b,0,1,r,b,1,1};
 glUseProgram(graphicsPrograms.textured());glActiveTexture(GL_TEXTURE0);glBindTexture(GL_TEXTURE_2D,tex);glUniform1i(graphicsPrograms.textureSampler(),0);
 glEnableVertexAttribArray(graphicsPrograms.texturePosition());glEnableVertexAttribArray(graphicsPrograms.textureUv());
 glVertexAttribPointer(graphicsPrograms.texturePosition(),2,GL_FLOAT,GL_FALSE,4*sizeof(GLfloat),v);glVertexAttribPointer(graphicsPrograms.textureUv(),2,GL_FLOAT,GL_FALSE,4*sizeof(GLfloat),v+2);
 glBlendFunc(GL_SRC_ALPHA,additive?GL_ONE:GL_ONE_MINUS_SRC_ALPHA);glDrawArrays(GL_TRIANGLE_STRIP,0,4);
 glBlendFunc(GL_SRC_ALPHA,GL_ONE_MINUS_SRC_ALPHA);glDisableVertexAttribArray(graphicsPrograms.texturePosition());glDisableVertexAttribArray(graphicsPrograms.textureUv());glBindTexture(GL_TEXTURE_2D,0);
}
void drawMapCellLayer(const std::string&libName,int index,float left,float top,float scale,bool bottomAlign){
 if(index<0)return;MapTexture m;GLuint tex=mapTexture(libName,index,m);if(!tex)return;
 float y=bottomAlign?top+32.0f*scale-float(m.h)*scale:top;
 drawMapTexture(tex,left,y,float(m.w)*scale,float(m.h)*scale,false);
}

std::shared_ptr<void> decodeHuman(const std::string&path){
 size_t dot=path.find_last_of('.');std::string stem=dot==std::string::npos?path:path.substr(0,dot);
 std::string wixPath=stem+".WIX";struct stat st{};
 if(stat(wixPath.c_str(),&st)!=0){wixPath=stem+".wix";}
 MapLibrary library;
 if(!loadWilLibraryFiles(path,wixPath,library)){LOGE("Hum WIL/WIX format or paired index validation failed");return {}; }
 const uint32_t count=uint32_t(library.offsets.size());
 // Action/direction addressing follows Actor.pas: stand 0.., walk 64.., run 128..
 std::vector<uint32_t> wanted;
 for(uint32_t dir=0;dir<8;dir++)for(uint32_t f=0;f<4;f++)wanted.push_back(dir*8+f);
 for(uint32_t dir=0;dir<8;dir++)for(uint32_t f=0;f<6;f++)wanted.push_back(64+dir*8+f);
 // Run is a separate official HA action group, not a faster playback of Walk.
 for(uint32_t dir=0;dir<8;dir++)for(uint32_t f=0;f<6;f++)wanted.push_back(128+dir*8+f);

 std::vector<Frame> decodedFrames;
 std::unordered_map<uint32_t,size_t> decodedFrameSlot;
 for(uint32_t idx:wanted){
  if(idx>=count)continue;
  Frame frame;if(!decodeWilImage(library,idx,frame))continue;
  decodedFrameSlot[idx]=decodedFrames.size();decodedFrames.push_back(std::move(frame));
 }
 int standCount=0,walkCount=0,runCount=0;
 for(uint32_t dir=0;dir<8;dir++){
  for(uint32_t f=0;f<4;f++)if(decodedFrameSlot.count(dir*8+f))standCount++;
  for(uint32_t f=0;f<6;f++){
   if(decodedFrameSlot.count(64+dir*8+f))walkCount++;
   if(decodedFrameSlot.count(128+dir*8+f))runCount++;
  }
 }
 if(standCount<32){LOGE("Only %d/32 directional stand frames decoded",standCount);return {}; }
 std::string decodeSummary;
 if(walkCount<48||runCount<48){
  decodeSummary="Actor actions incomplete: stand "+std::to_string(standCount)+"/32 walk "+std::to_string(walkCount)+"/48 run "+std::to_string(runCount)+"/48";
 }else decodeSummary="Decoded official 8-way stand, walk and run action groups";
 LOGI("%s: %s",decodeSummary.c_str(),path.c_str());
 auto decoded=std::make_shared<HumanDecodeData>();
 decoded->frames=std::move(decodedFrames);
 decoded->frameSlot=std::move(decodedFrameSlot);
 decoded->summary=std::move(decodeSummary);
 return decoded;
}
void uploadHumanTextureBatch(){
 std::lock_guard<std::mutex> assetLock(humanAssetMutex);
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
  if(!engineRuntime.gpuResources().adoptTexture("human:"+std::to_string(i),tex)){glDeleteTextures(1,&tex);continue;}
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
 // The official HA action table uses six frames for walk and run groups.
 // Both action groups shift one map cell; run must not skip an intermediate cell.
 activeRun=runMode;activeFrameMs=activeRun?120:90;
 activeStepMs=6*activeFrameMs;
 direction=requestedDirection.load(std::memory_order_relaxed);
 static const int dx[8]={0,1,1,1,0,-1,-1,-1};
 static const int dy[8]={-1,-1,0,1,1,1,0,-1};
 stepDx=dx[direction];stepDy=dy[direction];stepTiles=1;
 // The joystick resolves one adjacent destination tile per completed action.
 const int nextX=int(worldTileX)+stepDx,nextY=int(worldTileY)+stepDy;
 if(!canMoveTo(nextX,nextY)){walking=false;walkProgress=0.0;return;}
 walkFrame=0;walkProgress=0.0;walking=true;walkClock=now;
}
void updateActor(std::chrono::steady_clock::time_point now){
 if(moveRequested.load(std::memory_order_acquire)&&!walking)beginStep(now);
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
  if(moveRequested.load(std::memory_order_acquire))beginStep(walkClock);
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
 // Fixed 800x600 logical canvas; the GL viewport handles physical-screen letterboxing.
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
 std::lock_guard<std::mutex> assetLock(humanAssetMutex);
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
 glUseProgram(graphicsPrograms.textured());glActiveTexture(GL_TEXTURE0);glBindTexture(GL_TEXTURE_2D,textures[slot]);glUniform1i(graphicsPrograms.textureSampler(),0);
 glEnableVertexAttribArray(graphicsPrograms.texturePosition());glEnableVertexAttribArray(graphicsPrograms.textureUv());
 glVertexAttribPointer(graphicsPrograms.texturePosition(),2,GL_FLOAT,GL_FALSE,4*sizeof(GLfloat),v);glVertexAttribPointer(graphicsPrograms.textureUv(),2,GL_FLOAT,GL_FALSE,4*sizeof(GLfloat),v+2);
 glDrawArrays(GL_TRIANGLE_STRIP,0,4);glDisableVertexAttribArray(graphicsPrograms.texturePosition());glDisableVertexAttribArray(graphicsPrograms.textureUv());glBindTexture(GL_TEXTURE_2D,0);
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
 const int actorRow=int(std::floor(py+0.5));bool actorDrawn=false;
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

 // Prefetch a two-tile ring outside the current viewport after visible work has
 // been queued. This preserves FIFO priority for on-screen tiles while keeping
 // nearby ground, middle and object frames warm for continuous movement.
 const int prefetchMinX=std::max(0,minX-2),prefetchMaxX=std::min(mapScene.width-1,maxX+2);
 const int prefetchMinY=std::max(0,minY-2),prefetchMaxY=std::min(mapScene.height-1,maxY+2);
 for(int y=prefetchMinY;y<=prefetchMaxY;y++)for(int x=prefetchMinX;x<=prefetchMaxX;x++){
  if(x>=minX&&x<=maxX&&y>=minY&&y<=maxY)continue;
  const MapCell* cell=mapScene.at(x,y);
  if(!cell)continue;
  MapTexture ignored;
  if(cell->back>=0&&(x&1)==0&&(y&1)==0)mapTexture("Tiles",cell->back,ignored);
  if(cell->middle>=0)mapTexture("SmTiles",cell->middle,ignored);
  if(cell->front>=0)mapTexture(objectLibraryName(cell->frontArea),cell->front,ignored);
 }
}
}

extern "C" JNIEXPORT void JNICALL
Java_com_dongyimanhuang_engine_MainActivity_nativeSetScene(JNIEnv*,jclass,jint sceneId){
 static constexpr const char* names[]={
  "INTRO","LOGIN","SELECT_COUNTRY","SELECT_CHARACTER","CREATE_CHARACTER",
  "LOADING","LOGIN_NOTICE","GAME","MAIN_MENU","RESOURCE_PREVIEW","REGISTER","LOGIN_GATE"
 };
 if(sceneId<0||sceneId>=static_cast<jint>(sizeof(names)/sizeof(names[0]))){
  LOGE("Rejected unknown client scene id: %d",sceneId);
  return;
 }
 engineRuntime.clientEngine().setScene(std::make_unique<AndroidFlowScene>(sceneId,names[sceneId]));
}
extern "C" JNIEXPORT void JNICALL
Java_com_dongyimanhuang_engine_MainActivity_nativeSetResourceRoot(JNIEnv*env,jclass,jstring path){
 const char*p=env->GetStringUTFChars(path,nullptr);if(p){
  
  {std::lock_guard<std::mutex> assetLock(humanAssetMutex);releaseGpuAssets();frames.clear();frameSlot.clear();texturesReady=false;humanUploadCursor=0;}
  humanDecodeStarted.store(false,std::memory_order_release);humanDecodeReady.store(false,std::memory_order_release);
  resourceRoot=p;
  const uint64_t generation=engineRuntime.setResourceRoot(resourceRoot);
  resourceGeneration.store(generation,std::memory_order_release);
  env->ReleaseStringUTFChars(path,p);mapLoadAttempted=false;mapLoaded=false;mapScene=MapScene{};
  mapTextureHits=mapTextureMisses=mapTextureEvictions=0;
  
  statusText="Scanning "+resourceRoot+"/data and Map";LOGI("%s",statusText.c_str());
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
 if(!decodeWilImage(library,uint32_t(imageIndex),frame))return nullptr;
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


extern "C" JNIEXPORT jboolean JNICALL
Java_com_dongyimanhuang_engine_MainActivity_nativeKeyDown(JNIEnv*,jclass,jint keyCode){
 return engineRuntime.clientEngine().keyDown(int(keyCode))?JNI_TRUE:JNI_FALSE;
}
extern "C" JNIEXPORT jboolean JNICALL
Java_com_dongyimanhuang_engine_MainActivity_nativeKeyUp(JNIEnv*,jclass,jint keyCode){
 return engineRuntime.clientEngine().keyUp(int(keyCode))?JNI_TRUE:JNI_FALSE;
}
extern "C" JNIEXPORT void JNICALL
Java_com_dongyimanhuang_engine_MainActivity_nativeConfigureCharacterButton(JNIEnv*,jclass,jint index,jfloat x,jfloat y,jfloat width,jfloat height){
 auto* scene=dynamic_cast<AndroidFlowScene*>(engineRuntime.clientEngine().scenes().active());
 if(scene)scene->configureCharacterButton(int(index),x,y,width,height);
}
extern "C" JNIEXPORT void JNICALL
Java_com_dongyimanhuang_engine_MainActivity_nativeConfigureServerPanel(JNIEnv*,jclass,jfloat left,jfloat top,jfloat width,jfloat height){
 auto* scene=dynamic_cast<AndroidFlowScene*>(engineRuntime.clientEngine().scenes().active());
 if(scene)scene->configureServerPanel(left,top,width,height);
}
extern "C" JNIEXPORT void JNICALL
Java_com_dongyimanhuang_engine_MainActivity_nativeConfigureServerButton(JNIEnv*,jclass,jint index,jfloat x,jfloat y,jfloat width,jfloat height,jboolean visible){
 auto* scene=dynamic_cast<AndroidFlowScene*>(engineRuntime.clientEngine().scenes().active());
 if(scene)scene->configureServerButton(int(index),x,y,width,height,visible==JNI_TRUE);
}
extern "C" JNIEXPORT void JNICALL
Java_com_dongyimanhuang_engine_MainActivity_nativeConfigureServerClose(JNIEnv*,jclass,jfloat x,jfloat y,jfloat width,jfloat height){
 auto* scene=dynamic_cast<AndroidFlowScene*>(engineRuntime.clientEngine().scenes().active());
 if(scene)scene->configureServerClose(x,y,width,height);
}
extern "C" JNIEXPORT void JNICALL
Java_com_dongyimanhuang_engine_MainActivity_nativeConfigureLoginPanel(JNIEnv*,jclass,jfloat left,jfloat top,jfloat width,jfloat height){
 auto* scene=dynamic_cast<AndroidFlowScene*>(engineRuntime.clientEngine().scenes().active());
 if(scene)scene->configureLoginPanel(left,top,width,height);
}
extern "C" JNIEXPORT void JNICALL
Java_com_dongyimanhuang_engine_MainActivity_nativeConfigureLoginButton(JNIEnv*,jclass,jint frame,jfloat x,jfloat y,jfloat width,jfloat height){
 auto* scene=dynamic_cast<AndroidFlowScene*>(engineRuntime.clientEngine().scenes().active());
 if(scene)scene->configureLoginButton(int(frame),x,y,width,height);
}
extern "C" JNIEXPORT jboolean JNICALL
Java_com_dongyimanhuang_engine_MainActivity_nativePointerDownLogical(JNIEnv*,jclass,jfloat x,jfloat y){
 return engineRuntime.clientEngine().scenes().pointerDown({float(x),float(y)})?JNI_TRUE:JNI_FALSE;
}
extern "C" JNIEXPORT jboolean JNICALL
Java_com_dongyimanhuang_engine_MainActivity_nativePointerMoveLogical(JNIEnv*,jclass,jfloat x,jfloat y){
 return engineRuntime.clientEngine().scenes().pointerMove({float(x),float(y)})?JNI_TRUE:JNI_FALSE;
}
extern "C" JNIEXPORT jboolean JNICALL
Java_com_dongyimanhuang_engine_MainActivity_nativePointerUpLogical(JNIEnv*,jclass,jfloat x,jfloat y){
 return engineRuntime.clientEngine().scenes().pointerUp({float(x),float(y)})?JNI_TRUE:JNI_FALSE;
}
extern "C" JNIEXPORT void JNICALL
Java_com_dongyimanhuang_engine_MainActivity_nativePointerCancelLogical(JNIEnv*,jclass){
 engineRuntime.clientEngine().scenes().pointerCancel();
}
extern "C" JNIEXPORT jboolean JNICALL
Java_com_dongyimanhuang_engine_MainActivity_nativePointerDown(JNIEnv*,jclass,jfloat x,jfloat y){
 return engineRuntime.clientEngine().pointerDown({float(x),float(y)})?JNI_TRUE:JNI_FALSE;
}
extern "C" JNIEXPORT jboolean JNICALL
Java_com_dongyimanhuang_engine_MainActivity_nativePointerMove(JNIEnv*,jclass,jfloat x,jfloat y){
 return engineRuntime.clientEngine().pointerMove({float(x),float(y)})?JNI_TRUE:JNI_FALSE;
}
extern "C" JNIEXPORT jboolean JNICALL
Java_com_dongyimanhuang_engine_MainActivity_nativePointerUp(JNIEnv*,jclass,jfloat x,jfloat y){
 return engineRuntime.clientEngine().pointerUp({float(x),float(y)})?JNI_TRUE:JNI_FALSE;
}
extern "C" JNIEXPORT void JNICALL
Java_com_dongyimanhuang_engine_MainActivity_nativePointerCancel(JNIEnv*,jclass){
 engineRuntime.clientEngine().pointerCancel();
}
extern "C" JNIEXPORT void JNICALL
Java_com_dongyimanhuang_engine_MainActivity_nativeSetMovementMode(JNIEnv*,jclass,jint mode){
 runMode=(mode==1);LOGI("Movement mode: %s",runMode?"RUN":"WALK");
}
extern "C" JNIEXPORT void JNICALL
Java_com_dongyimanhuang_engine_MainActivity_nativeSetMoveVector(JNIEnv*,jclass,jfloat x,jfloat y){
 const int dx=(x>0.35f)?1:((x<-.35f)?-1:0),dy=(y>0.35f)?1:((y<-.35f)?-1:0);
 if(dx!=0||dy!=0){
  requestedDirection.store(directionIndex(dx,dy),std::memory_order_relaxed);
  moveRequested.store(true,std::memory_order_release);
 }else{
  moveRequested.store(false,std::memory_order_release);
 }
}
extern "C" JNIEXPORT void JNICALL
Java_com_dongyimanhuang_engine_MainActivity_nativeSetCameraZoom(JNIEnv*,jclass,jfloat zoom){
 cameraZoom=std::clamp(float(zoom),0.5f,2.0f);
 LOGI("Camera zoom: %.3f",cameraZoom);
}

extern "C" JNIEXPORT void JNICALL
Java_com_dongyimanhuang_engine_MainActivity_nativePause(JNIEnv*,jclass){
 engineRuntime.shutdown();
 if(!humanDecodeReady.load(std::memory_order_acquire))
  humanDecodeStarted.store(false,std::memory_order_release);
 LOGI("EngineRuntime paused; decode workers joined");
}
extern "C" JNIEXPORT void JNICALL
Java_com_dongyimanhuang_engine_MainActivity_nativeResume(JNIEnv*,jclass){
 engineRuntime.start();
 LOGI("EngineRuntime resumed");
}
extern "C" JNIEXPORT void JNICALL
Java_com_dongyimanhuang_engine_MainActivity_nativeShutdown(JNIEnv*,jclass){
 engineRuntime.shutdown();
 LOGI("EngineRuntime shutdown complete");
}
extern "C" JNIEXPORT void JNICALL
Java_com_dongyimanhuang_engine_MainActivity_nativeSurfaceCreated(JNIEnv*,jclass){
 if(!engineRuntime.onGlContextCreated())LOGE("EngineRuntime failed to bind the current EGL context thread");
 if(!humanDecodeReady.load(std::memory_order_acquire))
  humanDecodeStarted.store(false,std::memory_order_release);
 engineRuntime.start();
 releaseGpuAssets();
 // onSurfaceCreated is called for a newly-created EGL context. Previous GL
 // program names are invalid in this context and must not be deleted here.
 graphicsPrograms.abandon();
 const char*sv="attribute vec2 aPosition;void main(){gl_Position=vec4(aPosition,0.,1.);}";
 const char*sf="precision mediump float;uniform vec4 uColor;void main(){gl_FragColor=uColor;}";
 const char*tv="attribute vec2 aPosition;attribute vec2 aUv;varying vec2 vUv;void main(){gl_Position=vec4(aPosition,0.,1.);vUv=aUv;}";
 const char*tf="precision mediump float;varying vec2 vUv;uniform sampler2D uTexture;void main(){gl_FragColor=texture2D(uTexture,vUv);}";
 const GLuint solid=program(sv,sf),textured=program(tv,tf);
 graphicsPrograms.replace(solid,textured,
  solid?glGetAttribLocation(solid,"aPosition"):-1,
  solid?glGetUniformLocation(solid,"uColor"):-1,
  textured?glGetAttribLocation(textured,"aPosition"):-1,
  textured?glGetAttribLocation(textured,"aUv"):-1,
  textured?glGetUniformLocation(textured,"uTexture"):-1);
 if(!graphicsPrograms.ready())LOGE("GLES program set initialization failed");
 texturesReady=false;humanUploadCursor=0;mapTextureHits=mapTextureMisses=mapTextureEvictions=0;
 glDisable(GL_DEPTH_TEST);glEnable(GL_BLEND);glBlendFunc(GL_SRC_ALPHA,GL_ONE_MINUS_SRC_ALPHA);LOGI("GLES2 renderer ready for fixed 800x600 logical canvas");
}
extern "C" JNIEXPORT void JNICALL
Java_com_dongyimanhuang_engine_MainActivity_nativeSurfaceChanged(JNIEnv*,jclass,jint w,jint h){
 surfaceW=std::max(1,int(w));surfaceH=std::max(1,int(h));
 engineRuntime.clientEngine().resize(surfaceW,surfaceH);
 const float scale=std::min(float(surfaceW)/float(LOGICAL_WIDTH),float(surfaceH)/float(LOGICAL_HEIGHT));
 const int viewportW=std::max(1,int(std::lround(float(LOGICAL_WIDTH)*scale)));
 const int viewportH=std::max(1,int(std::lround(float(LOGICAL_HEIGHT)*scale)));
 const int viewportX=(surfaceW-viewportW)/2;
 const int viewportY=(surfaceH-viewportH)/2;
 glViewport(viewportX,viewportY,viewportW,viewportH);
 LOGI("Fixed logical viewport %dx%d -> surface %dx%d, viewport %d,%d %dx%d, scale %.4f",LOGICAL_WIDTH,LOGICAL_HEIGHT,surfaceW,surfaceH,viewportX,viewportY,viewportW,viewportH,scale);
}
extern "C" JNIEXPORT void JNICALL
Java_com_dongyimanhuang_engine_MainActivity_nativeRenderFrame(JNIEnv*,jclass){
 static auto previousFrame=std::chrono::steady_clock::now();
 const auto now=std::chrono::steady_clock::now();
 const double deltaSeconds=std::chrono::duration<double>(now-previousFrame).count();
 previousFrame=now;
 engineRuntime.clientEngine().update(std::clamp(deltaSeconds,0.0,0.1));
 glClearColor(.02f,.025f,.022f,1);glClear(GL_COLOR_BUFFER_BIT);
 uploadOneDecodedMapTexture();
 if(!humanDecodeStarted.load(std::memory_order_acquire)&&!resourceRoot.empty()){
  mir2::engine::DecodeRequest request;
  const uint64_t generation=resourceGeneration.load(std::memory_order_acquire);
  const std::string root=resourceRoot;
  request.generation=generation;request.key="human:"+root;
  request.decodePayload=[root]()->std::shared_ptr<void>{
   std::string path;
   if(!findHum(root+"/data",0,path)&&!findHum(root,0,path)){
    LOGE("Hum.wil not found below %s",root.c_str());
    return {};
   }
   LOGI("Actor archive discovered on decode worker: %s",path.c_str());
   return decodeHuman(path);
  };
  request.payloadSize=[](const std::shared_ptr<void>& payload)->size_t{
   auto human=std::static_pointer_cast<HumanDecodeData>(payload);
   if(!human)return 0;
   size_t total=0;
   for(const auto& frame:human->frames)total+=frame.rgba.size();
   return total;
  };
  if(engineRuntime.decoder().submit(std::move(request))){
   humanDecodeStarted.store(true,std::memory_order_release);
   LOGI("Actor archive discovery/decode submitted to EngineRuntime scheduler");
  }
 }
 if(!mapLoadAttempted&&!resourceRoot.empty()){
  mir2::engine::DecodeRequest request;
  const uint64_t generation=resourceGeneration.load(std::memory_order_acquire);
  const std::string root=resourceRoot;
  request.generation=generation;request.key="map-scene:"+root;
  request.decodePayload=[root]()->std::shared_ptr<void>{
   std::string path,preferred;
   if(findNamedFile(root,"0.map",0,preferred))path=preferred;
   else if(!findFirstMapFile(root,0,path))return {};
   auto loaded=std::make_shared<MapSceneDecodeData>();
   if(!mir2::assets::loadMapAsset(path,loaded->scene,loaded->spawnX,loaded->spawnY))return {};
   return loaded;
  };
  request.payloadSize=[](const std::shared_ptr<void>& payload)->size_t{
   auto loaded=std::static_pointer_cast<MapSceneDecodeData>(payload);
   return loaded?loaded->scene.cells.size()*sizeof(MapCell):0;
  };
  if(engineRuntime.decoder().submit(std::move(request))){
   mapLoadAttempted=true;
   LOGI("MAP parse submitted to EngineRuntime scheduler");
  }
 }
 uploadHumanTextureBatch();
 updateActor(std::chrono::steady_clock::now());
 if(mapLoaded)drawMapScene();else{drawSceneGrid();drawActor();}
 drawUiRenderCommands();
}
