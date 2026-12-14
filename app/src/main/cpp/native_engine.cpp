#include <jni.h>
#include <GLES2/gl2.h>
#include <algorithm>
#include <cctype>
#include <cmath>
#include <cstdint>
#include <filesystem>
#include <fstream>
#include <string>
#include <vector>

namespace {
int screenW=800, screenH=600, viewX=0, viewY=0, viewW=800, viewH=600;
GLuint textureIds[4]={0,0,0,0}, shaderProgram=0;

bool worldMode=false, collisionDebug=false, movementRun=false;
void fallbackFill(float x,float y,float w,float h,float r,float g,float b);
void fallbackFrame(float x,float y,float w,float h);
float moveAxisX=0.0f, moveAxisY=0.0f, playerX=800.0f, playerY=600.0f;
struct BlockRect { float x,y,w,h; };
const BlockRect cityBlocks[] = {
 {420,330,210,150},{700,250,190,170},{1040,350,210,150},
 {360,760,230,180},{720,790,210,170},{1080,760,220,180},
 {40,40,250,190},{1310,40,250,190},{40,970,250,190},{1310,970,250,190}
};
bool collides(float x,float y) {
    if(x<18||y<18||x>1582||y>1182) return true;
    for(const auto& b:cityBlocks)
        if(x+12>b.x&&x-12<b.x+b.w&&y+12>b.y&&y-12<b.y+b.h) return true;
    return false;
}
void drawWorld() {
    const float camX=std::clamp(playerX-400.0f,0.0f,800.0f);
    const float camY=std::clamp(playerY-300.0f,0.0f,600.0f);
    fallbackFill(0,0,800,600,.12f,.22f,.12f);
    for(int y=0;y<1200;y+=64) for(int x=0;x<1600;x+=64) {
        const float sx=x-camX, sy=y-camY;
        if(sx>800||sy>600||sx+64<0||sy+64<0) continue;
        const bool road=(x>560&&x<1040)||(y>500&&y<700);
        const float v=((x/64+y/64)%2)?0.025f:0.0f;
        if(road) fallbackFill(sx,sy,64,64,.38f+v,.31f+v,.21f+v);
        else fallbackFill(sx,sy,64,64,.16f+v,.29f+v,.15f+v);
    }
    // Main-city paved cross and decorative plaza.
    fallbackFill(0,276-camY,1600,150,.39f,.32f,.23f);
    fallbackFill(326-camX,0,150,1200,.39f,.32f,.23f);
    fallbackFill(590-camX,450-camY,420,300,.48f,.39f,.27f);
    fallbackFrame(590-camX,450-camY,420,300);
    for(const auto& b:cityBlocks) {
        const float sx=b.x-camX, sy=b.y-camY;
        fallbackFill(sx,sy,b.w,b.h,.22f,.13f,.085f);
        fallbackFill(sx+8,sy+8,b.w-16,b.h-16,.42f,.29f,.17f);
        fallbackFill(sx+18,sy+18,b.w-36,12,.58f,.43f,.25f);
        fallbackFrame(sx,sy,b.w,b.h);
        if(collisionDebug) fallbackFrame(sx-2,sy-2,b.w+4,b.h+4);
    }
    // Player avatar: shadow, body, head and facing marker.
    const float px=playerX-camX, py=playerY-camY;
    fallbackFill(px-15,py+8,30,8,.05f,.06f,.04f);
    fallbackFill(px-9,py-7,18,24,.12f,.24f,.62f);
    fallbackFill(px-7,py-21,14,14,.78f,.59f,.39f);
    fallbackFill(px-10,py-24,20,6,.25f,.16f,.08f);
    if(collisionDebug) {
        fallbackFrame(px-12,py-12,24,24);
        fallbackFrame(8,8,784,584);
    }
}
int textureW[4]={0,0,0,0}, textureH[4]={0,0,0,0}, textureX[4]={0,0,0,0}, textureY[4]={0,0,0,0};

std::string lower(std::string s) {
    std::transform(s.begin(),s.end(),s.begin(),[](unsigned char c){return static_cast<char>(std::tolower(c));});
    return s;
}
std::string resolveFile(const std::string& requested) {
    namespace fs=std::filesystem;
    std::error_code ec;
    if(fs::exists(requested,ec)) return requested;
    fs::path p(requested), dir=p.parent_path();
    if(dir.empty()) dir=".";
    if(!fs::is_directory(dir,ec)) return {};
    const auto target=lower(p.filename().string());
    for(const auto& e:fs::directory_iterator(dir,ec)) {
        if(ec) break;
        if(lower(e.path().filename().string())==target) return e.path().string();
    }
    return {};
}
bool u32(std::ifstream& f,uint32_t& v) {
    unsigned char b[4]{};
    if(!f.read(reinterpret_cast<char*>(b),4)) return false;
    v=uint32_t(b[0])|(uint32_t(b[1])<<8)|(uint32_t(b[2])<<16)|(uint32_t(b[3])<<24);
    return true;
}
bool i16(std::ifstream& f,int16_t& v) {
    unsigned char b[2]{};
    if(!f.read(reinterpret_cast<char*>(b),2)) return false;
    v=static_cast<int16_t>(uint16_t(b[0])|(uint16_t(b[1])<<8));
    return true;
}
int alignedRow(int w,int bpp){return (((w*bpp)+31)/32)*4;}

GLuint makeShader(GLenum type,const char* src) {
    GLuint s=glCreateShader(type); glShaderSource(s,1,&src,nullptr); glCompileShader(s);
    GLint ok=0; glGetShaderiv(s,GL_COMPILE_STATUS,&ok);
    if(!ok){glDeleteShader(s);return 0;} return s;
}
void ensureShader() {
    if(shaderProgram) return;
    const char* vs="attribute vec2 aPos;attribute vec2 aUv;varying vec2 vUv;void main(){gl_Position=vec4(aPos,0.0,1.0);vUv=aUv;}";
    const char* fs="precision mediump float;varying vec2 vUv;uniform sampler2D uTex;void main(){gl_FragColor=texture2D(uTex,vUv);}";
    GLuint v=makeShader(GL_VERTEX_SHADER,vs), f=makeShader(GL_FRAGMENT_SHADER,fs);
    if(!v||!f){if(v)glDeleteShader(v);if(f)glDeleteShader(f);return;}
    shaderProgram=glCreateProgram(); glAttachShader(shaderProgram,v);glAttachShader(shaderProgram,f);
    glBindAttribLocation(shaderProgram,0,"aPos");glBindAttribLocation(shaderProgram,1,"aUv");
    glLinkProgram(shaderProgram);glDeleteShader(v);glDeleteShader(f);
    GLint ok=0;glGetProgramiv(shaderProgram,GL_LINK_STATUS,&ok);
    if(!ok){glDeleteProgram(shaderProgram);shaderProgram=0;}
}

std::string resolveWilPath(const std::string& requested) {
    std::string found=resolveFile(requested);
    if(!found.empty()) return found;
    namespace fs=std::filesystem;
    fs::path p(requested), root=p.parent_path();
    std::error_code ec;
    if(root.empty()) root=".";
    if(!fs::is_directory(root,ec)) return {};
    for(const auto& entry:fs::directory_iterator(root,ec)) {
        if(ec) break;
        if(entry.is_directory() && lower(entry.path().filename().string())=="data") {
            found=resolveFile((entry.path()/p.filename()).string());
            if(!found.empty()) return found;
        }
    }
    return {};
}
bool decodeWil(const std::string& requested,int index,int& width,int& height,std::vector<uint8_t>& rgba) {
    const std::string path=resolveWilPath(requested); if(path.empty()||index<0)return false;
    std::ifstream wil(path,std::ios::binary); if(!wil)return false;
    char magic[5]{};if(!wil.read(magic,5))return false;
    const bool ilib=std::string(magic,5)=="#ILIB";
    uint32_t count=0,colors=0,paletteSize=0,ver=0;int bt=0;
    if(ilib){
        wil.seekg(40,std::ios::beg);
        if(!u32(wil,ver)||!u32(wil,count)||!u32(wil,colors)||!u32(wil,paletteSize))return false;
        bt=ver==0?0:1;
    }else{
        wil.seekg(36,std::ios::cur);
        if(!u32(wil,count)||!u32(wil,colors)||!u32(wil,paletteSize)||!u32(wil,ver))return false;
        if(ver==0){bt=1;wil.seekg(-4,std::ios::cur);}else bt=0;
    }
    if(count==0||count>100000||static_cast<uint32_t>(index)>=count)return false;
    (void)paletteSize;
    std::vector<uint8_t> palette(1024);
    if(!wil.read(reinterpret_cast<char*>(palette.data()),1024))return false;

    std::filesystem::path wixPath(path);wixPath.replace_extension(".wix");
    const std::string wixResolved=resolveFile(wixPath.string());if(wixResolved.empty())return false;
    std::ifstream wix(wixResolved,std::ios::binary);if(!wix)return false;
    char wixMagic[5]{};if(!wix.read(wixMagic,5))return false;
    const bool iindx=std::string(wixMagic,5)=="#INDX";
    uint32_t indexCount=0,wixVer=0;
    if(iindx){wix.seekg(44,std::ios::beg);if(!u32(wix,indexCount))return false;}
    else{
        wix.seekg(36,std::ios::cur);
        if(!u32(wix,indexCount)||!u32(wix,wixVer))return false;
        (void)wixVer;
        if(bt==1)wix.seekg(-4,std::ios::cur);
    }
    if(indexCount!=count)return false;
    wix.seekg(static_cast<std::streamoff>(index)*4,std::ios::cur);
    uint32_t offset=0;if(!u32(wix,offset)||offset==0)return false;
    wil.clear();wil.seekg(static_cast<std::streamoff>(offset),std::ios::beg);
    int16_t w=0,h=0,hotX=0,hotY=0;
    if(!i16(wil,w)||!i16(wil,h)||!i16(wil,hotX)||!i16(wil,hotY))return false;
    (void)hotX; (void)hotY;
    if(bt==0)wil.seekg(4,std::ios::cur);
    width=w;height=h;if(width<=0||height<=0||width>4096||height>4096)return false;
    const bool rgb565=colors>256;const int stride=alignedRow(width,rgb565?16:8);
    std::vector<uint8_t> raw(static_cast<size_t>(stride)*height);
    if(!wil.read(reinterpret_cast<char*>(raw.data()),static_cast<std::streamsize>(raw.size())))return false;
    rgba.assign(static_cast<size_t>(width)*height*4,0);
    // WIL scanlines are stored bottom-up. Convert them to top-down RGBA rows
    // here; drawTexture() then maps V=0 to the visual top exactly once.
    for(int y=0;y<height;++y){
        const int dstY=height-1-y;
        for(int x=0;x<width;++x){
            const size_t dst=(static_cast<size_t>(dstY)*width+x)*4;
            if(rgb565){
                const size_t src=static_cast<size_t>(y)*stride+x*2;
                const uint16_t px=uint16_t(raw[src])|(uint16_t(raw[src+1])<<8);
                if(px){rgba[dst]=uint8_t(((px>>11)&31)<<3);rgba[dst+1]=uint8_t(((px>>5)&63)<<2);rgba[dst+2]=uint8_t((px&31)<<3);rgba[dst+3]=255;}
            }else{
                const uint8_t pi=raw[static_cast<size_t>(y)*stride+x];const size_t src=static_cast<size_t>(pi)*4;
                rgba[dst]=palette[src+2];rgba[dst+1]=palette[src+1];rgba[dst+2]=palette[src];rgba[dst+3]=pi?255:0;
            }
        }
    }
    return true;
}
void drawTexture(int slot) {
    if(slot<0||slot>=4||!textureIds[slot]||!shaderProgram)return;
    const float left=textureX[slot]/400.0f-1.0f;
    const float right=(textureX[slot]+textureW[slot])/400.0f-1.0f;
    const float top=1.0f-textureY[slot]/300.0f;
    const float bottom=1.0f-(textureY[slot]+textureH[slot])/300.0f;
    // Android canvas uses top-left origin; invert V here so WIL frames are upright on the GL surface.
    const GLfloat v[]={left,bottom,0,1, right,bottom,1,1, left,top,0,0, right,top,1,0};
    glUseProgram(shaderProgram);glActiveTexture(GL_TEXTURE0);glBindTexture(GL_TEXTURE_2D,textureIds[slot]);
    glUniform1i(glGetUniformLocation(shaderProgram,"uTex"),0);
    glEnableVertexAttribArray(0);glEnableVertexAttribArray(1);
    glVertexAttribPointer(0,2,GL_FLOAT,GL_FALSE,4*sizeof(GLfloat),v);
    glVertexAttribPointer(1,2,GL_FLOAT,GL_FALSE,4*sizeof(GLfloat),v+2);
    glEnable(GL_BLEND);glBlendFunc(GL_SRC_ALPHA,GL_ONE_MINUS_SRC_ALPHA);
    glDrawArrays(GL_TRIANGLE_STRIP,0,4);glDisable(GL_BLEND);
    glDisableVertexAttribArray(0);glDisableVertexAttribArray(1);
}
void fallbackFill(float x,float y,float w,float h,float r,float g,float b){
    int l=viewX+int(std::lround(x*viewW/800.0f)), rr=viewX+int(std::lround((x+w)*viewW/800.0f));
    int bot=viewY+viewH-int(std::lround((y+h)*viewH/600.0f)), top=viewY+viewH-int(std::lround(y*viewH/600.0f));
    glEnable(GL_SCISSOR_TEST);glScissor(l,bot,std::max(1,rr-l),std::max(1,top-bot));
    glClearColor(r,g,b,1);glClear(GL_COLOR_BUFFER_BIT);
}
void fallbackFrame(float x,float y,float w,float h){
    fallbackFill(x,y,w,3,.72f,.56f,.30f);fallbackFill(x,y+h-3,w,3,.72f,.56f,.30f);
    fallbackFill(x,y,3,h,.72f,.56f,.30f);fallbackFill(x+w-3,y,3,h,.72f,.56f,.30f);
}
}

extern "C" JNIEXPORT void JNICALL
Java_com_mir2_android_NativeGameRenderer_nativeInit(JNIEnv*,jobject,jint w,jint h){
    screenW=std::max(1,int(w));screenH=std::max(1,int(h));for(int i=0;i<4;++i)textureIds[i]=0;shaderProgram=0;
}
extern "C" JNIEXPORT void JNICALL
Java_com_mir2_android_NativeGameRenderer_nativeResize(JNIEnv*,jobject,jint w,jint h){
    screenW=std::max(1,int(w));screenH=std::max(1,int(h));
    float scale=std::min(screenW/800.0f,screenH/600.0f);
    viewW=std::max(1,int(std::lround(800*scale)));viewH=std::max(1,int(std::lround(600*scale)));
    viewX=(screenW-viewW)/2;viewY=(screenH-viewH)/2;glViewport(0,0,screenW,screenH);
}
extern "C" JNIEXPORT jboolean JNICALL
Java_com_mir2_android_NativeGameRenderer_nativeLoadWilFrame(JNIEnv* env,jobject,jstring filePath,jint frameIndex,jint slot,jint x,jint y) {
    if(slot<0||slot>=4)return JNI_FALSE;
    const char* p=env->GetStringUTFChars(filePath,nullptr);if(!p)return JNI_FALSE;
    int w=0,h=0;std::vector<uint8_t> pixels;bool ok=decodeWil(p,int(frameIndex),w,h,pixels);
    env->ReleaseStringUTFChars(filePath,p);if(!ok)return JNI_FALSE;
    ensureShader();if(!shaderProgram)return JNI_FALSE;
    if(textureIds[slot])glDeleteTextures(1,&textureIds[slot]);
    glGenTextures(1,&textureIds[slot]);glBindTexture(GL_TEXTURE_2D,textureIds[slot]);
    glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
    glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
    glPixelStorei(GL_UNPACK_ALIGNMENT,1);glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA,w,h,0,GL_RGBA,GL_UNSIGNED_BYTE,pixels.data());
    textureW[slot]=w;textureH[slot]=h;textureX[slot]=int(x);textureY[slot]=int(y);
    return glGetError()==GL_NO_ERROR?JNI_TRUE:JNI_FALSE;
}
extern "C" JNIEXPORT jint JNICALL
Java_com_mir2_android_NativeGameRenderer_nativeHitTest(JNIEnv*,jobject,jfloat sx,jfloat sy) {
    if(viewW<=0||viewH<=0)return 0;
    const float x=(sx-viewX)*800.0f/viewW;
    const float y=(sy-viewY)*600.0f/viewH;
    if(x<0||x>=800||y<0||y>=600)return 0;
    auto inside=[&](float l,float t,float w,float h){return x>=l&&x<l+w&&y>=t&&y<t+h;};
    // Prguse[60] panel at (252,173), hit areas from mirgo's Delphi-aligned login layout.
    if(inside(252+168,173+165,73,32))return 3; // submit
    if(inside(252+131,173+204,117,32))return 5; // change password
    if(inside(252+26,173+204,102,32))return 4; // register
    if(inside(252+252,173+28,16,23))return 6; // close
    return 0;
}
extern "C" JNIEXPORT void JNICALL
Java_com_mir2_android_NativeGameRenderer_nativeEnterWorld(JNIEnv*,jobject) {
    worldMode=true; playerX=800.0f; playerY=600.0f; moveAxisX=0.0f; moveAxisY=0.0f;
}
extern "C" JNIEXPORT void JNICALL
Java_com_mir2_android_NativeGameRenderer_nativeSetMovement(JNIEnv*,jobject,jfloat x,jfloat y,jboolean running) {
    moveAxisX=std::clamp(float(x),-1.0f,1.0f); moveAxisY=std::clamp(float(y),-1.0f,1.0f);
    movementRun=running==JNI_TRUE;
}
extern "C" JNIEXPORT void JNICALL
Java_com_mir2_android_NativeGameRenderer_nativeSetCollisionDebug(JNIEnv*,jobject,jboolean enabled) {
    collisionDebug=enabled==JNI_TRUE;
}
extern "C" JNIEXPORT void JNICALL
Java_com_mir2_android_NativeGameRenderer_nativeRender(JNIEnv*,jobject) {
    glDisable(GL_SCISSOR_TEST);glViewport(0,0,screenW,screenH);
    glClearColor(.025f,.018f,.015f,1);glClear(GL_COLOR_BUFFER_BIT);
    glViewport(viewX,viewY,viewW,viewH);
    if(worldMode) {
        float dx=moveAxisX, dy=moveAxisY;
        const float len=std::sqrt(dx*dx+dy*dy);
        if(len>1.0f){dx/=len;dy/=len;}
        const float speed=movementRun?3.4f:1.65f;
        const float nx=playerX+dx*speed, ny=playerY+dy*speed;
        if(!collides(nx,playerY)) playerX=nx;
        if(!collides(playerX,ny)) playerY=ny;
        drawWorld();
        glDisable(GL_SCISSOR_TEST);
        return;
    }
    if(textureIds[0]) {
        textureX[0]=0;textureY[0]=0;textureW[0]=800;textureH[0]=600;
        drawTexture(0);
        if(textureIds[1])drawTexture(1);
        glViewport(0,0,screenW,screenH);
        return;
    }
    glViewport(0,0,screenW,screenH);
    fallbackFill(0,0,800,600,.105f,.070f,.047f);fallbackFill(8,8,784,584,.20f,.13f,.075f);fallbackFrame(8,8,784,584);
    fallbackFill(46,40,112,520,.30f,.24f,.17f);fallbackFill(54,48,96,504,.39f,.31f,.22f);fallbackFrame(46,40,112,520);
    fallbackFill(642,40,112,520,.30f,.24f,.17f);fallbackFill(650,48,96,504,.39f,.31f,.22f);fallbackFrame(642,40,112,520);
    fallbackFill(238,176,324,250,.105f,.071f,.050f);fallbackFill(244,182,312,238,.24f,.17f,.105f);fallbackFrame(238,176,324,250);
    fallbackFill(286,244,228,38,.075f,.055f,.042f);fallbackFrame(286,244,228,38);
    fallbackFill(286,300,228,38,.075f,.055f,.042f);fallbackFrame(286,300,228,38);
    fallbackFill(334,354,132,42,.43f,.24f,.105f);fallbackFrame(334,354,132,42);
    glDisable(GL_SCISSOR_TEST);
}
