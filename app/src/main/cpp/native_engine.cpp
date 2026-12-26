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
#include <unordered_map>
#include <limits>
#include <iterator>
#include <chrono>

namespace {
int screenW=800, screenH=600, viewX=0, viewY=0, viewW=800, viewH=600;
GLuint textureIds[24]={0}, shaderProgram=0;
int uiScreen=0, pressedHit=0;

bool worldMode=false, collisionDebug=false, movementRun=false;
void fallbackFill(float x,float y,float w,float h,float r,float g,float b);
void fallbackFrame(float x,float y,float w,float h);
float moveAxisX=0.0f, moveAxisY=0.0f, playerX=0.0f, playerY=0.0f;
struct MapCell { uint8_t flag=0, fileIdx=255; uint16_t obj1=65535, obj2=65535; };
struct MapTile { uint8_t fileIdx=255; uint16_t image=65535; };
struct MapTexture { GLuint id=0; int width=0,height=0; };
struct PlayerTexture { GLuint id=0; int width=0,height=0,hotX=0,hotY=0; };
std::unordered_map<int,PlayerTexture> playerTextureCache;
std::unordered_map<int,MapTexture> characterTextureCache;
std::string characterAssetPath;
struct CharacterSlot { bool valid=false; int job=0; int gender=0; bool selected=false; };
CharacterSlot characterSlots[2];
int mapWidth=0,mapHeight=0;
int playerDirection=0;
int64_t lastWorldTickMs=0;
uint64_t worldFrameCounter=0;
float cameraX=0.0f,cameraY=0.0f;
bool cameraInitialized=false;
std::unordered_map<uint64_t,uint64_t> mapTextureLastUse;
std::string mapAssetRoot,mapFileName,mapDescription,mapLoadError;
std::vector<MapCell> mapCells;
std::vector<MapTile> mapTiles;
std::unordered_map<uint64_t,MapTexture> mapTextureCache;
const char* mapWilFiles[14]={
 "tilesc.wil","tiles30c.wil","Tiles5c.wil","smtilesc.wil",
 "housesc.wil","cliffsc.wil","dungeonsc.wil","innersc.wil",
 "furnituresc.wil","wallsc.wil","smobjectsc.wil","animationsc.wil",
 "object1c.wil","object2c.wil"
};
const char* mapWilFallbacks[14]={
 "tiles.wil","tiles30.wil","tiles5.wil","smtiles.wil",
 "houses.wil","cliffs.wil","dungeons.wil","inners.wil",
 "furnitures.wil","walls.wil","smobjects.wil","animations.wil",
 "object1.wil","object2.wil"
};
void drawWorld();
int textureW[24]={0}, textureH[24]={0}, textureX[24]={0}, textureY[24]={0};
// Keep WIL frame pivots for sprite/actor consumers. Delphi TDControl UI painting uses
// the control's Left/Top directly, so UI frames intentionally remain top-left anchored.
int textureHotX[24]={0}, textureHotY[24]={0};

std::string lower(std::string s) {
    std::transform(s.begin(),s.end(),s.begin(),[](unsigned char c){return static_cast<char>(std::tolower(c));});
    return s;
}
std::string resolveFile(const std::string& requested) {
    namespace fs=std::filesystem;
    std::error_code ec;
    const fs::path requestedPath(requested);
    if(fs::is_regular_file(requestedPath,ec) && !ec) return requestedPath.string();
    ec.clear();
    fs::path dir=requestedPath.parent_path();
    if(dir.empty()) dir=".";
    if(!fs::is_directory(dir,ec) || ec) return {};
    const auto target=lower(requestedPath.filename().string());
    fs::directory_iterator it(dir,fs::directory_options::skip_permission_denied,ec), end;
    while(!ec && it!=end) {
        std::error_code typeEc;
        if(it->is_regular_file(typeEc) && !typeEc &&
           lower(it->path().filename().string())==target) return it->path().string();
        it.increment(ec);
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
    const fs::path p(requested);
    fs::path root=p.parent_path();
    // When the caller already supplied root/Data/file.wil, walk from the
    // resource root so both Data and data are resolved on case-sensitive FS.
    if(lower(root.filename().string())=="data") root=root.parent_path();
    std::error_code ec;
    if(root.empty()) root=".";
    if(!fs::is_directory(root,ec) || ec) return {};
    fs::directory_iterator it(root,fs::directory_options::skip_permission_denied,ec), end;
    while(!ec && it!=end) {
        std::error_code typeEc;
        if(it->is_directory(typeEc) && !typeEc &&
           lower(it->path().filename().string())=="data") {
            found=resolveFile((it->path()/p.filename()).string());
            if(!found.empty()) return found;
        }
        it.increment(ec);
    }
    return {};
}
bool decodeWil(const std::string& requested,int index,int& width,int& height,std::vector<uint8_t>& rgba,int* outHotX=nullptr,int* outHotY=nullptr) {
    const std::string path=resolveWilPath(requested); if(path.empty()||index<0)return false;
    std::error_code fileEc;
    const uintmax_t wilSize=std::filesystem::file_size(path,fileEc);
    if(fileEc || wilSize<1060 || wilSize>512ULL*1024ULL*1024ULL) return false;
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
    const std::streamoff frameDataStart=wil.tellg();
    if(frameDataStart<0 || static_cast<uint64_t>(frameDataStart)>wilSize) return false;

    std::filesystem::path wixPath(path);wixPath.replace_extension(".wix");
    const std::string wixResolved=resolveFile(wixPath.string());if(wixResolved.empty())return false;
    fileEc.clear();
    const uintmax_t wixSize=std::filesystem::file_size(wixResolved,fileEc);
    if(fileEc || wixSize<48 || wixSize>64ULL*1024ULL*1024ULL) return false;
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
    const std::streamoff indexTablePos=wix.tellg();
    if(indexTablePos<0 || static_cast<uint64_t>(indexTablePos)>wixSize ||
       static_cast<uint64_t>(index)>((wixSize-static_cast<uint64_t>(indexTablePos))/4ULL) ||
       (static_cast<uint64_t>(indexTablePos)+static_cast<uint64_t>(index)*4ULL+4ULL)>wixSize) return false;
    wix.seekg(indexTablePos+static_cast<std::streamoff>(index)*4,std::ios::beg);
    uint32_t offset=0;if(!u32(wix,offset)||offset==0||offset<static_cast<uint64_t>(frameDataStart)||
       offset>wilSize||wilSize-offset<8) return false;
    wil.clear();wil.seekg(static_cast<std::streamoff>(offset),std::ios::beg);
    int16_t w=0,h=0,hotX=0,hotY=0;
    if(!i16(wil,w)||!i16(wil,h)||!i16(wil,hotX)||!i16(wil,hotY))return false;
    if(outHotX) *outHotX=static_cast<int>(hotX);
    if(outHotY) *outHotY=static_cast<int>(hotY);
    if(bt==0)wil.seekg(4,std::ios::cur);
    if(!wil) return false;
    width=w;height=h;if(width<=0||height<=0||width>4096||height>4096)return false;
    const bool rgb565=colors>256;const int stride=alignedRow(width,rgb565?16:8);
    const uint64_t rawBytes=static_cast<uint64_t>(stride)*static_cast<uint64_t>(height);
    const std::streamoff pixelPos=wil.tellg();
    if(pixelPos<0 || static_cast<uint64_t>(pixelPos)>wilSize ||
       rawBytes>wilSize-static_cast<uint64_t>(pixelPos) || rawBytes>128ULL*1024ULL*1024ULL) return false;
    std::vector<uint8_t> raw(static_cast<size_t>(rawBytes));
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

bool getMapTexture(int fileIndex,int imageIndex,MapTexture& out);
bool loadBichMap(const std::string& root) {
    namespace fs=std::filesystem;
    mapWidth=mapHeight=0; mapCells.clear(); mapTiles.clear(); mapFileName.clear();
    mapDescription.clear(); mapAssetRoot=root;
    worldFrameCounter=0; cameraInitialized=false; mapTextureLastUse.clear();
    for(auto& item:mapTextureCache) if(item.second.id) glDeleteTextures(1,&item.second.id);
    mapTextureCache.clear();
    for(auto& item:playerTextureCache) if(item.second.id) glDeleteTextures(1,&item.second.id);
    playerTextureCache.clear();
    lastWorldTickMs=0;
    std::error_code ec;
    std::vector<fs::path> candidates;
    // Map loading is on-demand. Inspect only the known Map directories' immediate
    // children; never recursively walk the user's entire resource tree.
    for(const auto& base : {fs::path(root)/"Map",fs::path(root)/"map",
                            fs::path(root)/"Data"/"Map",fs::path(root)/"Data"/"map",
                            fs::path(root)/"data"/"Map",fs::path(root)/"data"/"map"}) {
        ec.clear();
        if(!fs::is_directory(base,ec) || ec) continue;
        fs::directory_iterator it(base,fs::directory_options::skip_permission_denied,ec), end;
        while(!ec && it!=end) {
            std::error_code itemEc;
            if(it->is_regular_file(itemEc) && !itemEc &&
               lower(it->path().extension().string())==".map") {
                std::error_code sizeEc;
                const auto size=fs::file_size(it->path(),sizeEc);
                if(!sizeEc && size>=28 && size<=256ULL*1024ULL*1024ULL)
                    candidates.push_back(it->path());
            }
            it.increment(ec);
        }
    }
    std::sort(candidates.begin(),candidates.end());
    auto hasBich=[](const std::string& value) {
        const std::string v=lower(value);
        return v.find("bich")!=std::string::npos || v.find("biqi")!=std::string::npos ||
               v.find("bichon")!=std::string::npos || value.find("比奇")!=std::string::npos;
    };
    fs::path selected;
    std::vector<uint8_t> selectedBytes;
    for(const auto& path:candidates) {
        std::ifstream f(path,std::ios::binary);
        if(!f) continue;
        std::vector<uint8_t> bytes((std::istreambuf_iterator<char>(f)),{});
        if(bytes.size()<28) continue;
        const std::string headerDesc(reinterpret_cast<const char*>(bytes.data()),20);
        if(!hasBich(path.filename().string())&&!hasBich(headerDesc)) continue;
        const int w=int16_t(uint16_t(bytes[22])|(uint16_t(bytes[23])<<8));
        const int h=int16_t(uint16_t(bytes[24])|(uint16_t(bytes[25])<<8));
        if(w<16||h<16||w>4096||h>4096) continue;
        const uint64_t required=28ULL+(uint64_t(w)*uint64_t(h)/4ULL)*4ULL+uint64_t(w)*uint64_t(h)*12ULL;
        if(bytes.size()<required) continue;
        selected=path; selectedBytes=std::move(bytes); break;
    }
    if(selected.empty()) {
        mapLoadError="未找到可识别的比奇城地图（Map/*bich*.map）。请确认 mir2/Map 中包含比奇城地图文件。";
        return false;
    }
    const auto& b=selectedBytes;
    mapDescription.assign(reinterpret_cast<const char*>(b.data()),20);
    while(!mapDescription.empty() && (mapDescription.back()=='\0'||mapDescription.back()==' ')) mapDescription.pop_back();
    mapWidth=int16_t(uint16_t(b[22])|(uint16_t(b[23])<<8));
    mapHeight=int16_t(uint16_t(b[24])|(uint16_t(b[25])<<8));
    const size_t tileCount=size_t(mapWidth)*size_t(mapHeight)/4;
    const size_t cellCount=size_t(mapWidth)*size_t(mapHeight);
    mapTiles.resize(tileCount);
    size_t offset=28;
    for(size_t i=0;i<tileCount;++i) {
        mapTiles[i].fileIdx=b[offset];
        mapTiles[i].image=uint16_t(b[offset+2])|(uint16_t(b[offset+3])<<8);
        offset+=4;
    }
    mapCells.resize(cellCount);
    for(size_t i=0;i<cellCount;++i) {
        mapCells[i].flag=b[offset];
        mapCells[i].fileIdx=b[offset+3];
        mapCells[i].obj1=uint16_t(b[offset+4])|(uint16_t(b[offset+5])<<8);
        mapCells[i].obj2=uint16_t(b[offset+6])|(uint16_t(b[offset+7])<<8);
        offset+=12;
    }
    mapFileName=selected.filename().string();
    const int cx=mapWidth/2,cy=mapHeight/2;
    int bestX=-1,bestY=-1,bestDistance=std::numeric_limits<int>::max();
    for(int radius=0;radius<std::max(mapWidth,mapHeight);++radius) {
        const int minX=std::max(0,cx-radius),maxX=std::min(mapWidth-1,cx+radius);
        const int minY=std::max(0,cy-radius),maxY=std::min(mapHeight-1,cy+radius);
        for(int x=minX;x<=maxX;++x) for(int y=minY;y<=maxY;++y) {
            if(std::max(std::abs(x-cx),std::abs(y-cy))!=radius) continue;
            if((mapCells[size_t(y)+size_t(x)*mapHeight].flag&0x01)==0) continue;
            const int d=(x-cx)*(x-cx)+(y-cy)*(y-cy);
            if(d<bestDistance){bestDistance=d;bestX=x;bestY=y;}
        }
        if(bestX>=0) break;
    }
    if(bestX<0) {
        mapLoadError="比奇城地图已找到，但地图中没有可通行出生格，已停止进入。";
        mapCells.clear();mapTiles.clear();mapWidth=mapHeight=0;return false;
    }
    playerX=bestX*48.0f+24.0f; playerY=bestY*32.0f+16.0f;
    // Do not enter a blank map: confirm at least one referenced ground tile can
    // actually be decoded from the user's WIL/WIX resource set.
    bool hasGroundTexture=false;
    for(const auto& tile:mapTiles) {
        MapTexture probe;
        if(tile.fileIdx!=255&&tile.image!=65535&&getMapTexture(tile.fileIdx,tile.image,probe)) {
            hasGroundTexture=true;break;
        }
    }
    if(!hasGroundTexture) {
        mapLoadError="已找到比奇城 MAP，但没有成功解码地面 WIL/WIX 素材。请检查 mir2/Data 中的 tiles*.wil/.wix 文件。";
        for(auto& item:mapTextureCache) if(item.second.id) glDeleteTextures(1,&item.second.id);
        mapTextureCache.clear();mapCells.clear();mapTiles.clear();mapWidth=mapHeight=0;
        return false;
    }
    mapLoadError.clear();
    return true;
}
bool getMapTexture(int fileIndex,int imageIndex,MapTexture& out) {
    if(fileIndex<0||fileIndex>=14||imageIndex<0||imageIndex>65534) return false;
    const uint64_t key=(uint64_t(uint32_t(fileIndex))<<32)|uint32_t(imageIndex);
    auto found=mapTextureCache.find(key);
    if(found!=mapTextureCache.end()){
        mapTextureLastUse[key]=worldFrameCounter;
        out=found->second;return out.id!=0;
    }
    int w=0,h=0;std::vector<uint8_t> rgba;
    const char* names[2]={mapWilFiles[fileIndex],mapWilFallbacks[fileIndex]};
    bool decoded=false;
    for(const char* name:names) {
        const std::string path=(std::filesystem::path(mapAssetRoot)/"Data"/name).string();
        if(decodeWil(path,imageIndex,w,h,rgba)){decoded=true;break;}
        const std::string rootPath=(std::filesystem::path(mapAssetRoot)/name).string();
        if(decodeWil(rootPath,imageIndex,w,h,rgba)){decoded=true;break;}
    }
    if(!decoded)return false;
    ensureShader();
    if(!shaderProgram)return false;
    MapTexture tex;tex.width=w;tex.height=h;
    glGenTextures(1,&tex.id);glBindTexture(GL_TEXTURE_2D,tex.id);
    glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
    glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
    glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);
    glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
    glPixelStorei(GL_UNPACK_ALIGNMENT,1);
    glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA,w,h,0,GL_RGBA,GL_UNSIGNED_BYTE,rgba.data());
    if(glGetError()!=GL_NO_ERROR){glDeleteTextures(1,&tex.id);return false;}
    mapTextureCache.emplace(key,tex);
    mapTextureLastUse[key]=worldFrameCounter;
    out=tex;return true;
}
bool getPlayerTexture(int frame,PlayerTexture& out) {
    auto cached=playerTextureCache.find(frame);
    if(cached!=playerTextureCache.end()){out=cached->second;return out.id!=0;}
    const std::string dataPath=(std::filesystem::path(mapAssetRoot)/"Data"/"Hum.wil").string();
    const std::string rootPath=(std::filesystem::path(mapAssetRoot)/"Hum.wil").string();
    int w=0,h=0,hotX=0,hotY=0;std::vector<uint8_t> rgba;
    bool decoded=decodeWil(dataPath,frame,w,h,rgba,&hotX,&hotY);
    if(!decoded) decoded=decodeWil(rootPath,frame,w,h,rgba,&hotX,&hotY);
    if(!decoded)return false;
    ensureShader();if(!shaderProgram)return false;
    PlayerTexture tex;tex.width=w;tex.height=h;tex.hotX=hotX;tex.hotY=hotY;
    glGenTextures(1,&tex.id);glBindTexture(GL_TEXTURE_2D,tex.id);
    glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
    glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
    glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);
    glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
    glPixelStorei(GL_UNPACK_ALIGNMENT,1);
    glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA,w,h,0,GL_RGBA,GL_UNSIGNED_BYTE,rgba.data());
    if(glGetError()!=GL_NO_ERROR){glDeleteTextures(1,&tex.id);return false;}
    playerTextureCache.emplace(frame,tex);out=tex;return true;
}
int playerFrameIndex(float dx,float dy,int moving,bool running,int64_t nowMs) {
    if(moving) {
        if(dy<0) playerDirection=dx<0?7:(dx>0?1:0);
        else if(dy>0) playerDirection=dx<0?5:(dx>0?3:4);
        else if(dx<0) playerDirection=6;
        else if(dx>0) playerDirection=2;
    }
    const int directionBase=playerDirection*8;
    if(!moving) return directionBase+int((nowMs/200)%4);
    if(running) return 128+directionBase+int((nowMs/120)%6);
    return 64+directionBase+int((nowMs/90)%6);
}
bool mapCellWalkable(float px,float py) {
    if(mapWidth<=0||mapHeight<=0)return false;
    const int x=int(std::floor(px/48.0f)),y=int(std::floor(py/32.0f));
    if(x<0||y<0||x>=mapWidth||y>=mapHeight)return false;
    return (mapCells[size_t(y)+size_t(x)*mapHeight].flag&0x01)!=0;
}
void drawMapTexture(const MapTexture& tex,float x,float y) {
    if(!tex.id||tex.width<=0||tex.height<=0||!shaderProgram)return;
    const float left=x/400.0f-1.0f,right=(x+tex.width)/400.0f-1.0f;
    const float top=1.0f-y/300.0f,bottom=1.0f-(y+tex.height)/300.0f;
    const GLfloat vertices[]={left,bottom,0,1,right,bottom,1,1,left,top,0,0,right,top,1,0};
    glUseProgram(shaderProgram);
    glActiveTexture(GL_TEXTURE0);
    glBindTexture(GL_TEXTURE_2D,tex.id);
    glUniform1i(glGetUniformLocation(shaderProgram,"uTex"),0);
    glEnableVertexAttribArray(0);
    glEnableVertexAttribArray(1);
    glVertexAttribPointer(0,2,GL_FLOAT,GL_FALSE,4*sizeof(GLfloat),vertices);
    glVertexAttribPointer(1,2,GL_FLOAT,GL_FALSE,4*sizeof(GLfloat),vertices+2);
    glEnable(GL_BLEND);
    glBlendFunc(GL_SRC_ALPHA,GL_ONE_MINUS_SRC_ALPHA);
    glDrawArrays(GL_TRIANGLE_STRIP,0,4);
    glDisable(GL_BLEND);
    glDisableVertexAttribArray(0);
    glDisableVertexAttribArray(1);
}
bool getCharacterTexture(int frame,MapTexture& out) {
    auto it=characterTextureCache.find(frame);
    if(it!=characterTextureCache.end()){out=it->second;return out.id!=0;}
    if(characterAssetPath.empty()) return false;
    int w=0,h=0;std::vector<uint8_t> rgba;
    if(!decodeWil(characterAssetPath,frame,w,h,rgba)) return false;
    ensureShader();if(!shaderProgram)return false;
    MapTexture tex;tex.width=w;tex.height=h;
    glGenTextures(1,&tex.id);glBindTexture(GL_TEXTURE_2D,tex.id);
    glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
    glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
    glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);
    glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
    glPixelStorei(GL_UNPACK_ALIGNMENT,1);
    glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA,w,h,0,GL_RGBA,GL_UNSIGNED_BYTE,rgba.data());
    if(glGetError()!=GL_NO_ERROR){glDeleteTextures(1,&tex.id);return false;}
    characterTextureCache.emplace(frame,tex);out=tex;return true;
}
void drawCharacterSlots() {
    const int64_t nowMs=std::chrono::duration_cast<std::chrono::milliseconds>(
        std::chrono::steady_clock::now().time_since_epoch()).count();
    for(int i=0;i<2;++i) {
        const auto& c=characterSlots[i]; if(!c.valid) continue;
        const int job=std::clamp(c.job,0,2), gender=std::clamp(c.gender,0,1);
        // mirgo/Delphi IntroScn: selected standing animation uses frames 40..55;
        // the idle/frozen pose uses frame 60, with +40 per job and +120 per sex.
        const bool standing=c.selected;
        const int frame=standing
            ? 40+job*40+gender*120+int((nowMs/300)%16)
            : 60+job*40+gender*120;
        MapTexture actor; if(!getCharacterTexture(frame,actor)) continue;
        const float positions[3][2][2]={
            {{71.0f,52.0f},{65.0f,55.0f}},
            {{77.0f,46.0f},{171.0f,97.0f}},
            {{85.0f,63.0f},{164.0f,103.0f}}
        };
        float x=positions[job][gender][0],y=positions[job][gender][1];
        // Standing frames for female mage/taoist use the source's adjusted origin.
        if(standing&&job==1&&gender==1){x-=30.0f;y-=14.0f;}
        if(standing&&job==2&&gender==1){x-=23.0f;y-=20.0f;}
        if(i==1){x+=340.0f;y+=2.0f;}
        drawMapTexture(actor,x,y);
    }
}
void drawWorld() {
    if(mapWidth<=0||mapHeight<=0){fallbackFill(0,0,800,600,.025f,.018f,.015f);return;}
    ++worldFrameCounter;
    // Keep only recently visible map textures; the MAP grid stays available,
    // while distant WIL frames are released after they leave the active view.
    if(worldFrameCounter%120==0) {
        for(auto it=mapTextureCache.begin();it!=mapTextureCache.end();) {
            const auto used=mapTextureLastUse.find(it->first);
            if(used==mapTextureLastUse.end() || worldFrameCounter-used->second>180) {
                if(it->second.id) glDeleteTextures(1,&it->second.id);
                mapTextureLastUse.erase(it->first);
                it=mapTextureCache.erase(it);
            } else ++it;
        }
    }
    const float maxX=std::max(0.0f,mapWidth*48.0f-800.0f),maxY=std::max(0.0f,mapHeight*32.0f-600.0f);
    const float camX=std::clamp(cameraInitialized?cameraX:playerX-400.0f,0.0f,maxX);
    const float camY=std::clamp(cameraInitialized?cameraY:playerY-300.0f,0.0f,maxY);
    fallbackFill(0,0,800,600,.035f,.027f,.020f);
    const int startX=std::max(0,int(camX/48.0f)-2),endX=std::min(mapWidth-1,int((camX+800)/48.0f)+2);
    const int startY=std::max(0,int(camY/32.0f)-2),endY=std::min(mapHeight-1,int((camY+600)/32.0f)+2);
    for(int x=(startX&~1);x<=endX;x+=2) for(int y=(startY&~1);y<=endY;y+=2) {
        if(x+1>=mapWidth||y+1>=mapHeight)continue;
        const size_t ti=size_t(y/2)+size_t(x/2)*size_t(mapHeight/2);
        if(ti>=mapTiles.size())continue;
        const auto& tile=mapTiles[ti];MapTexture tex;
        if(tile.fileIdx!=255&&tile.image!=65535&&getMapTexture(tile.fileIdx,tile.image,tex))
            drawMapTexture(tex,x*48.0f-camX,y*32.0f-camY);
    }
    struct WorldDrawItem {
        float sortY;
        int tieX;
        bool player;
        MapTexture texture;
        float x;
        float y;
    };
    std::vector<WorldDrawItem> drawQueue;
    drawQueue.reserve(static_cast<size_t>(endX-startX+1)*static_cast<size_t>(endY-startY+1)*2+1);
    // All MAP cell objects enter one painter-order queue. Do not split by
    // bitmap dimensions: image size is unrelated to front/back occlusion.
    for(int x=startX;x<=endX;++x) for(int y=startY;y<=endY;++y) {
        const auto& cell=mapCells[size_t(y)+size_t(x)*mapHeight];
        if(cell.fileIdx==255)continue;
        const int files[2]={(cell.fileIdx&0xF0)>>4,cell.fileIdx&0x0F};
        const uint16_t ids[2]={cell.obj1,cell.obj2};
        for(int k=0;k<2;++k) {
            if(ids[k]==65535||files[k]>=14)continue;
            MapTexture tex;
            if(!getMapTexture(files[k],ids[k],tex))continue;
            const float drawX=x*48.0f-camX;
            const float drawY=y*32.0f+32.0f-tex.height-camY;
            drawQueue.push_back({y*32.0f+32.0f,x*2+k,false,tex,drawX,drawY});
        }
    }
    const float px=playerX-camX,py=playerY-camY;
    const int64_t nowMs=std::chrono::duration_cast<std::chrono::milliseconds>(
        std::chrono::steady_clock::now().time_since_epoch()).count();
    const bool moving=std::sqrt(moveAxisX*moveAxisX+moveAxisY*moveAxisY)>0.08f;
    const int frame=playerFrameIndex(moveAxisX,moveAxisY,moving,movementRun,nowMs);
    PlayerTexture actor;
    MapTexture actorTexture{};
    float actorX=px-9.0f,actorY=py-24.0f;
    if(getPlayerTexture(frame,actor)) {
        actorTexture=MapTexture{actor.id,actor.width,actor.height};
        actorX=px+actor.hotX;
        actorY=py+actor.hotY;
    }
    // Player and map objects share the same Y-sorted painter queue. The
    // player's world Y is its foot/ground anchor, not the sprite's top edge.
    drawQueue.push_back({playerY,std::numeric_limits<int>::max(),true,actorTexture,actorX,actorY});
    std::stable_sort(drawQueue.begin(),drawQueue.end(),[](const WorldDrawItem& a,const WorldDrawItem& b) {
        if(a.sortY!=b.sortY)return a.sortY<b.sortY;
        return a.tieX<b.tieX;
    });
    for(const auto& item:drawQueue) {
        if(item.player) {
            if(item.texture.id) drawMapTexture(item.texture,item.x,item.y);
            else {
                // Keep a visible fallback only when the ten-year client Hum.wil is unavailable.
                fallbackFill(px-9,py-7,18,24,.12f,.24f,.62f);
                fallbackFill(px-7,py-21,14,14,.78f,.59f,.39f);
                fallbackFill(px-10,py-24,20,6,.25f,.16f,.08f);
            }
        } else {
            drawMapTexture(item.texture,item.x,item.y);
        }
    }
    if(collisionDebug)fallbackFrame(px-14,py-17,28,34);
}

void drawTexture(int slot) {
    if(slot<0||slot>=24||!textureIds[slot]||!shaderProgram)return;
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
    screenW=std::max(1,int(w));screenH=std::max(1,int(h));
    for(int i=0;i<24;++i){textureIds[i]=0;textureW[i]=textureH[i]=textureX[i]=textureY[i]=textureHotX[i]=textureHotY[i]=0;}
    shaderProgram=0;uiScreen=0;
    for(auto& item:characterTextureCache) if(item.second.id) glDeleteTextures(1,&item.second.id);
    characterTextureCache.clear();
    characterAssetPath.clear();
    characterSlots[0]=CharacterSlot{};characterSlots[1]=CharacterSlot{};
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
    if(slot<0||slot>=24)return JNI_FALSE;
    auto clearSlot=[&](){
        if(textureIds[slot])glDeleteTextures(1,&textureIds[slot]);
        textureIds[slot]=0;
        textureW[slot]=textureH[slot]=textureX[slot]=textureY[slot]=0;
        textureHotX[slot]=textureHotY[slot]=0;
    };
    const char* p=env->GetStringUTFChars(filePath,nullptr);
    if(!p){clearSlot();return JNI_FALSE;}
    int w=0,h=0,hotX=0,hotY=0;std::vector<uint8_t> pixels;
    const bool ok=decodeWil(p,int(frameIndex),w,h,pixels,&hotX,&hotY);
    env->ReleaseStringUTFChars(filePath,p);
    if(!ok){clearSlot();return JNI_FALSE;}
    ensureShader();
    if(!shaderProgram){clearSlot();return JNI_FALSE;}
    while(glGetError()!=GL_NO_ERROR) {}
    GLuint texture=0;
    glGenTextures(1,&texture);
    if(!texture){clearSlot();return JNI_FALSE;}
    glBindTexture(GL_TEXTURE_2D,texture);
    glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_LINEAR);
    glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_LINEAR);
    glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);
    glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
    glPixelStorei(GL_UNPACK_ALIGNMENT,1);
    glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA,w,h,0,GL_RGBA,GL_UNSIGNED_BYTE,pixels.data());
    if(glGetError()!=GL_NO_ERROR){glDeleteTextures(1,&texture);clearSlot();return JNI_FALSE;}
    if(textureIds[slot])glDeleteTextures(1,&textureIds[slot]);
    textureIds[slot]=texture;
    textureW[slot]=w;textureH[slot]=h;
    if(x==-1&&y==-1){textureX[slot]=(800-w)/2;textureY[slot]=(600-h)/2;}
    else {textureX[slot]=int(x);textureY[slot]=int(y);}
    textureHotX[slot]=hotX;textureHotY[slot]=hotY;
    return JNI_TRUE;
}
extern "C" JNIEXPORT void JNICALL
Java_com_mir2_android_NativeGameRenderer_nativeSetCharacterAssetPath(JNIEnv* env,jobject,jstring path) {
    const char* p=env->GetStringUTFChars(path,nullptr);if(!p)return;
    characterAssetPath=p;env->ReleaseStringUTFChars(path,p);
}
extern "C" JNIEXPORT void JNICALL
Java_com_mir2_android_NativeGameRenderer_nativeSetCharacterSlot(JNIEnv*,jobject,jint slot,jboolean valid,jint job,jint gender,jboolean selected) {
    if(slot<0||slot>=2)return;
    characterSlots[slot].valid=valid==JNI_TRUE;
    characterSlots[slot].job=std::clamp(int(job),0,2);
    characterSlots[slot].gender=std::clamp(int(gender),0,1);
    characterSlots[slot].selected=selected==JNI_TRUE;
}
extern "C" JNIEXPORT jintArray JNICALL
Java_com_mir2_android_NativeGameRenderer_nativeGetTextureRect(JNIEnv* env,jobject,jint slot) {
    jint values[4]={0,0,0,0};
    if(slot>=0&&slot<24){values[0]=textureX[slot];values[1]=textureY[slot];values[2]=textureW[slot];values[3]=textureH[slot];}
    jintArray result=env->NewIntArray(4);if(result)env->SetIntArrayRegion(result,0,4,values);return result;
}
extern "C" JNIEXPORT jint JNICALL
Java_com_mir2_android_NativeGameRenderer_nativeHitTest(JNIEnv*,jobject,jfloat sx,jfloat sy) {
    if(viewW<=0||viewH<=0)return 0;
    const float x=(sx-viewX)*800.0f/viewW;
    const float y=(sy-viewY)*600.0f/viewH;
    if(x<0||x>=800||y<0||y>=600)return 0;
    auto inside=[&](float l,float t,float w,float h){return x>=l&&x<l+w&&y>=t&&y<t+h;};
    auto insideTexture=[&](int slot){return slot>=0&&slot<24&&textureIds[slot]&&inside(textureX[slot],textureY[slot],textureW[slot],textureH[slot]);};
    if(uiScreen==1) {
        // Delphi FState.pas:912-925. Hit boxes are the exact WIL image bounds
        // populated by nativeLoadWilFrame, not separately guessed rectangles.
        if(insideTexture(3))return 1; // DscSelect1 -> character slot 0
        if(insideTexture(4))return 2; // DscSelect2 -> character slot 1
        if(insideTexture(5))return 3; // DscStart
        if(insideTexture(6))return 4; // DscNewChr
        if(insideTexture(7))return 5; // DscEraseChr
        if(insideTexture(8))return 6; // DscExit
        return 0;
    }
    if(uiScreen==2) {
        // Delphi child controls: class/sex hit zones use frames 74..78 bounds;
        // confirm and close use their own frames 51/52, positioned panel-locally.
        for(int slot=9;slot<=13;++slot) if(insideTexture(slot)) return slot+1;
        if(insideTexture(14))return 15; // DccCreateChrOk
        if(insideTexture(15))return 16; // DccCreateChrClose
        return 0;
    }
    if(uiScreen==3) {
        if(insideTexture(17))return 30; // local server 1
        if(insideTexture(18))return 31; // local server 2
        if(insideTexture(22))return 32; // DSSrvClose uses the decoded Prguse[64] bounds
        return 0;
    }
    if(uiScreen==4) {
        if(insideTexture(21))return 40; // DMsgDlgOk
        return 0;
    }
    if(uiScreen==5) {
        if(insideTexture(21))return 50; // DMsgDlgYes
        if(insideTexture(22))return 51; // DMsgDlgNo
        if(insideTexture(23))return 52; // DMsgDlgCancel
        return 0;
    }
    // Login page: Prguse[60] panel at (252,173).
    if(inside(252+168,173+165,73,32))return 3;
    if(inside(252+131,173+204,117,32))return 5;
    if(inside(252+26,173+204,102,32))return 4;
    if(inside(252+252,173+28,16,23))return 6;
    return 0;
}
extern "C" JNIEXPORT jstring JNICALL
Java_com_mir2_android_NativeGameRenderer_nativeLoadBichMap(JNIEnv* env,jobject,jstring rootPath) {
    const char* p=env->GetStringUTFChars(rootPath,nullptr);
    if(!p)return env->NewStringUTF("无法读取资源目录");
    const bool ok=loadBichMap(p);
    env->ReleaseStringUTFChars(rootPath,p);
    if(!ok)return env->NewStringUTF(mapLoadError.c_str());
    const std::string message="OK:比奇城地图已读取 "+mapFileName+"（"+std::to_string(mapWidth)+"×"+std::to_string(mapHeight)+"）";
    return env->NewStringUTF(message.c_str());
}
extern "C" JNIEXPORT void JNICALL
Java_com_mir2_android_NativeGameRenderer_nativeSetUiScreen(JNIEnv*,jobject,jint mode) {
    uiScreen=std::clamp(int(mode),0,5); pressedHit=0;
}
extern "C" JNIEXPORT void JNICALL
Java_com_mir2_android_NativeGameRenderer_nativeSetPressedHit(JNIEnv*,jobject,jint hit) {
    pressedHit=std::clamp(int(hit),0,64);
}
extern "C" JNIEXPORT void JNICALL
Java_com_mir2_android_NativeGameRenderer_nativeEnterWorld(JNIEnv*,jobject) {
    if(mapWidth<=0||mapHeight<=0)return;
    worldMode=true; moveAxisX=0.0f; moveAxisY=0.0f;
    cameraX=std::clamp(playerX-400.0f,0.0f,std::max(0.0f,mapWidth*48.0f-800.0f));
    cameraY=std::clamp(playerY-300.0f,0.0f,std::max(0.0f,mapHeight*32.0f-600.0f));
    cameraInitialized=true;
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
        const int64_t nowMs=std::chrono::duration_cast<std::chrono::milliseconds>(
            std::chrono::steady_clock::now().time_since_epoch()).count();
        const float dt=lastWorldTickMs==0?0.0f:std::clamp((nowMs-lastWorldTickMs)/1000.0f,0.0f,0.05f);
        lastWorldTickMs=nowMs;
        const bool moving=len>0.08f;
        const float speed=movementRun?205.0f:100.0f;
        const float nx=playerX+dx*speed*dt, ny=playerY+dy*speed*dt;
        if(mapCellWalkable(nx,playerY)) playerX=nx;
        if(mapCellWalkable(playerX,ny)) playerY=ny;
        const float targetX=std::clamp(playerX-400.0f,0.0f,std::max(0.0f,mapWidth*48.0f-800.0f));
        const float targetY=std::clamp(playerY-300.0f,0.0f,std::max(0.0f,mapHeight*32.0f-600.0f));
        const float follow=1.0f-std::exp(-8.0f*dt);
        cameraX+=(targetX-cameraX)*follow;
        cameraY+=(targetY-cameraY)*follow;
        (void)playerFrameIndex(dx,dy,moving,movementRun,nowMs);
        drawWorld();
        glDisable(GL_SCISSOR_TEST);
        return;
    }
    bool drewUi=false;
    if(uiScreen==0) {
        if(textureIds[0]) { drawTexture(0); drewUi=true; }
        if(textureIds[1]) { drawTexture(1); drewUi=true; }
    } else if(uiScreen==1) {
        // Character-selection controls follow Delphi TDControl painting:
        // FaceIndex art (Prguse 66..72) is drawn only while Downed. Their
        // decoded frame rectangles remain loaded for hit testing at all times.
        if(textureIds[2]) { drawTexture(2); drewUi=true; }
        drawCharacterSlots();
        if(pressedHit>=1&&pressedHit<=6) {
            const int slot=pressedHit+2;
            if(textureIds[slot]) { drawTexture(slot); drewUi=true; }
        }
    } else if(uiScreen==2) {
        // Main selection buttons are hidden while the child create window is active.
        if(textureIds[2]) { drawTexture(2); drewUi=true; }
        drawCharacterSlots();
        if(textureIds[19]) { drawTexture(19); drewUi=true; }
        // Frames 74..78 describe the clickable class/sex controls and are kept
        // loaded for hit testing; their artwork is already present in frame 73.
        // Drawing them independently duplicates/misplaces the icons.
        if(textureIds[16]) { drawTexture(16); drewUi=true; }
        if(textureIds[17]) { drawTexture(17); drewUi=true; }
        // Draw the pressed control state at its exact decoded Delphi origin.
        if(pressedHit>=10&&pressedHit<=14) {
            const int slot=pressedHit-1;
            if(textureIds[slot]) drawTexture(slot);
        }
        if(pressedHit==15&&textureIds[14]) drawTexture(14);
        if(pressedHit==16&&textureIds[15]) drawTexture(15);
    } else if(uiScreen==3) {
        // Server selection is also a modal over the shared stone-gate scene.
        // Draw the base scene first, then the single authoritative Prguse2 slab and buttons.
        if(textureIds[0]) { drawTexture(0); drewUi=true; }
        const int serverSlots[4]={16,17,18,22};
        for(int slot : serverSlots) if(textureIds[slot]) { drawTexture(slot); drewUi=true; }
        // Keep the pressed image at exactly the idle button's Delphi origin.
        if(pressedHit==30&&textureIds[20]) drawTexture(20);
        if(pressedHit==31&&textureIds[21]) drawTexture(21);
    } else if(uiScreen==4) {
        if(textureIds[20]) { drawTexture(20); drewUi=true; }
        if(textureIds[21]) { drawTexture(21); drewUi=true; }
    } else if(uiScreen==5) {
        for(int slot=20;slot<=23;++slot) if(textureIds[slot]) { drawTexture(slot); drewUi=true; }
    }
    if(drewUi) {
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
