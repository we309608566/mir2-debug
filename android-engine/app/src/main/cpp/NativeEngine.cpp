#include <jni.h>
#include <GLES2/gl2.h>
#include <android/log.h>
#include <algorithm>
#include <array>
#include <chrono>
#include <cctype>
#include <cstdint>
#include <cstring>
#include <dirent.h>
#include <fstream>
#include <string>
#include <sys/stat.h>
#include <utility>
#include <vector>

#define LOG_TAG "Mir2NativeEngine"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {
struct Frame { int w=0,h=0,px=0,py=0; std::vector<unsigned char> rgba; };
GLuint solidProgram=0, textureProgram=0;
GLint solidPos=-1, solidColor=-1, texPos=-1, texUv=-1, texSampler=-1;
int screenW=1, screenH=1;
std::string resourceRoot, statusText="Waiting for /mir2/data/Hum.wil";
std::vector<Frame> frames;
std::vector<GLuint> textures;
bool scanAttempted=false, texturesReady=false;
int frameNo=0;
std::chrono::steady_clock::time_point frameClock{};

uint16_t U16(const unsigned char*p){return static_cast<uint16_t>(p[0]|(uint16_t(p[1])<<8));}
int16_t I16(const unsigned char*p){return static_cast<int16_t>(U16(p));}
uint32_t U32(const unsigned char*p){return uint32_t(p[0])|(uint32_t(p[1])<<8)|(uint32_t(p[2])<<16)|(uint32_t(p[3])<<24);}
bool readAt(std::ifstream&f,uint64_t off,unsigned char*out,size_t n){
 f.clear(); f.seekg(static_cast<std::streamoff>(off),std::ios::beg); if(!f.good())return false;
 f.read(reinterpret_cast<char*>(out),static_cast<std::streamsize>(n)); return f.gcount()==static_cast<std::streamsize>(n);
}
std::string lower(std::string s){std::transform(s.begin(),s.end(),s.begin(),[](unsigned char c){return char(std::tolower(c));});return s;}
bool isDir(const std::string&p){struct stat st{};return stat(p.c_str(),&st)==0&&S_ISDIR(st.st_mode);}
bool findHum(const std::string&dir,int depth,std::string&out){
 if(depth>7)return false; DIR*d=opendir(dir.c_str()); if(!d)return false; dirent*e;
 while((e=readdir(d))){
  if(!strcmp(e->d_name,".")||!strcmp(e->d_name,".."))continue;
  std::string p=dir+"/"+e->d_name;
  if(isDir(p)){if(findHum(p,depth+1,out)){closedir(d);return true;}}
  else if(lower(e->d_name)=="hum.wil"){
   std::string stem=p.substr(0,p.find_last_of('.')); struct stat st{};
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

bool validLayout(std::ifstream&wil,std::ifstream&wix,uint64_t ws,uint64_t xs,
                 const unsigned char*header,uint32_t count,bool modern){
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
  uint64_t stride=uint64_t((w+3)/4*4);
  if(uint64_t(off)+rs+stride*h>ws)return false;
 }
 return true;
}
bool decodeHuman(const std::string&path){
 size_t dot=path.find_last_of('.');std::string stem=dot==std::string::npos?path:path.substr(0,dot);
 std::ifstream wil(path,std::ios::binary),wix(stem+".WIX",std::ios::binary);
 if(!wix.good()){wix.clear();wix.open(stem+".wix",std::ios::binary);}
 if(!wil.good()||!wix.good()){statusText="Hum.wil/WIX pair missing";return false;}
 wil.seekg(0,std::ios::end);uint64_t ws=uint64_t(wil.tellg());wix.seekg(0,std::ios::end);uint64_t xs=uint64_t(wix.tellg());
 unsigned char h[60]{};if(ws<56+1024||!readAt(wil,0,h,60)){statusText="Invalid Hum.wil header";return false;}
 uint32_t count=U32(h+44);if(!count||count>1000000){statusText="Invalid Hum.wil image count";return false;}
 // In the old format byte 56 is palette data; decide by validating both WIL/WIX layouts.
 bool modern=validLayout(wil,wix,ws,xs,h,count,true);
 bool legacy=validLayout(wil,wix,ws,xs,h,count,false);
 if(modern==legacy){statusText=modern?"Ambiguous WIL/WIX headers":"WIL/WIX header/index validation failed";return false;}
 uint32_t wh=modern?60:56,xh=modern?52:48,rs=modern?12:8;
 unsigned char palette[1024]{};if(!readAt(wil,wh,palette,sizeof(palette))){statusText="Palette read failed";return false;}
 frames.clear();
 // Official THumActor: 600 frames per dress; HA stand = start 0, 4 frames, skip 4, 200ms.
 // Direction 0 is therefore WIL image indices 0,1,2,3.
 for(uint32_t i=0;i<4;i++){
  unsigned char ob[4]{};if(!readAt(wix,xh+uint64_t(i)*4,ob,4))break;uint32_t off=U32(ob);
  if(!off)continue;unsigned char info[12]{};if(!readAt(wil,off,info,rs))continue;
  int w=I16(info),hh=I16(info+2),px=I16(info+4),py=I16(info+6);
  if(w<=0||hh<=0||w>2048||hh>2048)continue;
  uint32_t stride=uint32_t((w+3)/4*4);std::vector<unsigned char> indexed(size_t(stride)*hh);
  if(!readAt(wil,uint64_t(off)+rs,indexed.data(),indexed.size()))continue;
  Frame f;f.w=w;f.h=hh;f.px=px;f.py=py;f.rgba.resize(size_t(w)*hh*4);
  for(int y=0;y<hh;y++)for(int x=0;x<w;x++){
   unsigned char pi=indexed[size_t(hh-1-y)*stride+x];size_t d=(size_t(y)*w+x)*4,c=size_t(pi)*4;
   f.rgba[d]=palette[c+2];f.rgba[d+1]=palette[c+1];f.rgba[d+2]=palette[c];f.rgba[d+3]=pi==0?0:255;
  }
  frames.push_back(std::move(f));
 }
 if(frames.empty()){statusText="Hum.wil found, stand frames 0..3 empty";return false;}
 statusText="Decoded "+std::to_string(frames.size())+" original human stand frames";
 LOGI("%s: %s",statusText.c_str(),path.c_str());return true;
}
void uploadTextures(){
 if(frames.empty())return;textures.assign(frames.size(),0);glGenTextures(GLsizei(textures.size()),textures.data());
 for(size_t i=0;i<frames.size();i++){glBindTexture(GL_TEXTURE_2D,textures[i]);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_NEAREST);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);glPixelStorei(GL_UNPACK_ALIGNMENT,1);glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA,frames[i].w,frames[i].h,0,GL_RGBA,GL_UNSIGNED_BYTE,frames[i].rgba.data());}
 glBindTexture(GL_TEXTURE_2D,0);texturesReady=true;frameClock=std::chrono::steady_clock::now();
}
void drawActor(){
 if(textures.empty())return;auto now=std::chrono::steady_clock::now();
 if(now-frameClock>=std::chrono::milliseconds(200)){frameNo=(frameNo+1)%int(textures.size());frameClock=now;}
 const Frame&f=frames[size_t(frameNo)];float scale=std::min(2.0f,std::min(screenH*.56f/f.h,screenW*.36f/f.w));
 float hw=f.w*scale/screenW,hh=f.h*scale/screenH,cx=f.px*2.0f/screenW,cy=-.08f+f.py*2.0f/screenH;
 const GLfloat v[]={-hw+cx,hh+cy,0,0, hw+cx,hh+cy,1,0, -hw+cx,-hh+cy,0,1, hw+cx,-hh+cy,1,1};
 glUseProgram(textureProgram);glActiveTexture(GL_TEXTURE0);glBindTexture(GL_TEXTURE_2D,textures[size_t(frameNo)]);glUniform1i(texSampler,0);
 glEnableVertexAttribArray(texPos);glEnableVertexAttribArray(texUv);glVertexAttribPointer(texPos,2,GL_FLOAT,GL_FALSE,4*sizeof(GLfloat),v);glVertexAttribPointer(texUv,2,GL_FLOAT,GL_FALSE,4*sizeof(GLfloat),v+2);glDrawArrays(GL_TRIANGLE_STRIP,0,4);
 glDisableVertexAttribArray(texPos);glDisableVertexAttribArray(texUv);glBindTexture(GL_TEXTURE_2D,0);
}
}

extern "C" JNIEXPORT void JNICALL
Java_com_dongyimanhuang_engine_MainActivity_nativeSetResourceRoot(JNIEnv*env,jclass,jstring path){
 const char*p=env->GetStringUTFChars(path,nullptr);if(p){resourceRoot=p;env->ReleaseStringUTFChars(path,p);scanAttempted=false;frames.clear();textures.clear();texturesReady=false;statusText="Scanning "+resourceRoot+"/data/Hum.wil";LOGI("%s",statusText.c_str());}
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
 textures.clear();texturesReady=false;glDisable(GL_DEPTH_TEST);glEnable(GL_BLEND);glBlendFunc(GL_SRC_ALPHA,GL_ONE_MINUS_SRC_ALPHA);LOGI("OpenGL ES 2.0 scene renderer ready");
}
extern "C" JNIEXPORT void JNICALL
Java_com_dongyimanhuang_engine_MainActivity_nativeSurfaceChanged(JNIEnv*,jclass,jint w,jint h){screenW=std::max(1,int(w));screenH=std::max(1,int(h));glViewport(0,0,screenW,screenH);}
extern "C" JNIEXPORT void JNICALL
Java_com_dongyimanhuang_engine_MainActivity_nativeRenderFrame(JNIEnv*,jclass){
 glClearColor(.055f,.075f,.065f,1);glClear(GL_COLOR_BUFFER_BIT);drawRect(-.78f,-.78f,.78f,.78f,.12f,.16f,.13f,1);drawRect(-.78f,-.66f,.78f,-.64f,.42f,.34f,.22f,1);
 if(!scanAttempted&&!resourceRoot.empty()){scanAttempted=true;std::string p;if(findHum(resourceRoot+"/data",0,p)||findHum(resourceRoot,0,p))decodeHuman(p);else{statusText="Hum.wil not found below "+resourceRoot;LOGE("%s",statusText.c_str());}}
 if(!texturesReady&&!frames.empty())uploadTextures();drawActor();
}
