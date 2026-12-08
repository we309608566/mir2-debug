#include "ResourceArchive.h"
#include <algorithm>
#include <cstring>
#include <fstream>
#include <limits>

namespace mir2::assets {
namespace {
uint16_t U16(const unsigned char*p){return static_cast<uint16_t>(p[0]|(uint16_t(p[1])<<8));}
int16_t I16(const unsigned char*p){return static_cast<int16_t>(U16(p));}
uint32_t U32(const unsigned char*p){return uint32_t(p[0])|(uint32_t(p[1])<<8)|(uint32_t(p[2])<<16)|(uint32_t(p[3])<<24);}
bool readAt(std::ifstream&f,uint64_t off,unsigned char*out,size_t n){
 f.clear();f.seekg(static_cast<std::streamoff>(off),std::ios::beg);if(!f.good())return false;
 f.read(reinterpret_cast<char*>(out),static_cast<std::streamsize>(n));return f.gcount()==static_cast<std::streamsize>(n);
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
  // A non-zero index must point beyond the WIL header and palette. Treating
  // small garbage values as empty frames can make a modern WIX look like a
  // valid legacy index and leave both layout probes successful.
  if(off<wh+1024u)return false;
  unsigned char info[12]{};if(uint64_t(off)+rs>ws||!readAt(wil,off,info,rs))return false;
  int w=I16(info),h=I16(info+2);if(w==0&&h==0)continue;
  if(w<=0||h<=0||w>8192||h>8192)return false;
  uint64_t stride=(uint64_t(w)*bytesPerPixel*8u+31u)/32u*4u;
  if(uint64_t(off)+rs+stride*uint64_t(h)>ws)return false;
 }
 return true;
}
bool validAnniversaryLayout(std::ifstream&wil,std::ifstream&wix,uint64_t ws,uint64_t xs,uint32_t count,uint32_t recordSize,uint32_t bytesPerPixel){
 if(ws<56u+1024u||xs<48u)return false;
 unsigned char ixHeader[48]{};if(!readAt(wix,0,ixHeader,sizeof(ixHeader)))return false;
 if(std::memcmp(ixHeader,"#INDX",5)!=0)return false;
 uint32_t indexCount=U32(ixHeader+44);
 if(indexCount!=count||uint64_t(48)+uint64_t(indexCount)*4u>xs)return false;
 for(uint32_t i=0;i<count;i++){
  unsigned char ob[4]{};if(!readAt(wix,48u+uint64_t(i)*4u,ob,4))return false;
  uint32_t off=U32(ob);if(!off)continue;
  if(off<1080u)return false;
  unsigned char info[12]{};if(uint64_t(off)+recordSize>ws||!readAt(wil,off,info,recordSize))return false;
  int w=I16(info),h=I16(info+2);if(w<=0||h<=0||w>8192||h>8192)return false;
  uint64_t stride=(uint64_t(w)*bytesPerPixel*8u+31u)/32u*4u;
  if(uint64_t(off)+recordSize+stride*uint64_t(h)>ws)return false;
 }
 return true;
}
} // namespace
bool loadWilLibraryFiles(const std::string&wilPath,const std::string&wixPath,WilArchive&lib){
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
  // The existing Android resource reader in sjmir2's android-onebox-bootstrap
  // branch documents this paired #ILIB/#INDX layout. Its version flag controls
  // the 12-byte vs 8-byte image record while the headers remain 56/48 bytes.
  const uint32_t versionFlag=U32(header+40);
  rs=versionFlag==0?12u:8u;wh=56u;xh=48u;
  if(!validAnniversaryLayout(wil,wix,ws,xs,count,rs,bytesPerPixel))return false;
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
 lib=WilArchive{};lib.wilPath=wilPath;lib.wilSize=ws;lib.wilHeader=wh;lib.wixHeader=xh;
 lib.recordSize=rs;lib.colorCount=colorCount;lib.bytesPerPixel=bytesPerPixel;lib.offsets.resize(indexCount);
 if(!readAt(wil,wh,lib.palette.data(),lib.palette.size()))return false;
 for(uint32_t i=0;i<indexCount;i++){unsigned char b[4]{};if(!readAt(wix,uint64_t(xh)+uint64_t(i)*4u,b,4))return false;lib.offsets[i]=U32(b);}
 return true;
}
bool decodeWilImage(const WilArchive&lib,uint32_t index,Frame&out){
 if (index >= lib.offsets.size()) return false;
 uint32_t off = lib.offsets[index];
 if(off<lib.wilHeader+1024u||uint64_t(off)+lib.recordSize>lib.wilSize)return false;
 std::ifstream wil(lib.wilPath,std::ios::binary);if(!wil.good())return false;
 unsigned char info[12]{};if(!readAt(wil,off,info,lib.recordSize))return false;
 int w=I16(info),h=I16(info+2),px=I16(info+4),py=I16(info+6);
 if(w<=0||h<=0||w>2048||h>2048)return false;
 uint32_t stride=uint32_t((uint64_t(w)*lib.bytesPerPixel*8u+31u)/32u*4u);
 uint64_t bytes=uint64_t(stride)*uint64_t(h);
 if(uint64_t(off)+lib.recordSize+bytes>lib.wilSize)return false;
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
} // namespace mir2::assets
