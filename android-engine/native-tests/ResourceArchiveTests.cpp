#include "engine/assets/ResourceArchive.h"
#include <cassert>
#include <cstdint>
#include <cstdio>
#include <fstream>
#include <string>
#include <vector>
#include <unistd.h>

namespace {
void put16(std::vector<unsigned char>& b, size_t p, uint16_t v) {
    b[p] = static_cast<unsigned char>(v); b[p+1] = static_cast<unsigned char>(v >> 8);
}
void put32(std::vector<unsigned char>& b, size_t p, uint32_t v) {
    for (int i=0;i<4;i++) b[p+i] = static_cast<unsigned char>(v >> (8*i));
}
void putText(std::vector<unsigned char>& b, size_t p, const char* s) {
    for (size_t i=0;s[i];i++) b[p+i] = static_cast<unsigned char>(s[i]);
}
struct Fixture { std::string wil, wix; };
Fixture makeFixture(const std::string& tag, bool modern, bool anniversary, bool rgb565, bool truncateIndex=false) {
    const uint32_t wh = anniversary ? 56u : (modern ? 60u : 56u);
    const uint32_t xh = anniversary ? 48u : (modern ? 52u : 48u);
    const uint32_t rs = anniversary ? 12u : (modern ? 12u : 8u);
    const uint32_t off = wh + 1024u;
    const uint32_t bpp = rgb565 ? 2u : 1u;
    const uint32_t stride = ((bpp * 8u + 31u) / 32u) * 4u;
    std::vector<unsigned char> w(wh + 1024u + rs + stride, 0);
    std::vector<unsigned char> x(xh + (truncateIndex ? 0u : 4u), 0);
    if (anniversary) { putText(w,0,"#ILIB"); putText(x,0,"#INDX"); put32(w,40,0); }
    if (modern) { put32(w,56,1); put32(x,48,1); }
    put32(w,44,1);
    put32(w,48,rgb565 ? 65536u : 256u);
    put32(x,44,1);
    if (!truncateIndex) put32(x,xh,off);
    put16(w,off,1); put16(w,off+2,1); put16(w,off+4,0); put16(w,off+6,0);
    if (rs==12) put32(w,off+8,0);
    if (rgb565) put16(w,off+rs,0xF800);
    else { w[wh+1024u+1u*4u+0u]=3; w[wh+1024u+1u*4u+1u]=2; w[wh+1024u+1u*4u+2u]=1; w[off+rs]=1; }
    Fixture f{"/tmp/mir2-wil-"+tag+".wil","/tmp/mir2-wil-"+tag+".wix"};
    { std::ofstream o(f.wil,std::ios::binary); o.write(reinterpret_cast<const char*>(w.data()),static_cast<std::streamsize>(w.size())); }
    { std::ofstream o(f.wix,std::ios::binary); o.write(reinterpret_cast<const char*>(x.data()),static_cast<std::streamsize>(x.size())); }
    return f;
}
void removeFixture(const Fixture& f) { std::remove(f.wil.c_str()); std::remove(f.wix.c_str()); }
void verifyIndexed8(const std::string& tag,bool modern,bool anniversary) {
    auto f=makeFixture(tag,modern,anniversary,false);
    mir2::assets::WilArchive a;
    assert(mir2::assets::loadWilLibraryFiles(f.wil,f.wix,a));
    assert(a.offsets.size()==1 && a.offsets[0]==a.wilHeader+1024u);
    assert(a.recordSize==(modern||anniversary?12u:8u));
    mir2::assets::Frame frame;
    assert(mir2::assets::decodeWilImage(a,0,frame));
    assert(frame.w==1 && frame.h==1 && frame.rgba.size()==4);
    assert(frame.rgba[0]==1 && frame.rgba[1]==2 && frame.rgba[2]==3 && frame.rgba[3]==255);
    assert(!mir2::assets::decodeWilImage(a,1,frame));
    removeFixture(f);
}
}
int main() {
    verifyIndexed8("legacy",false,false);
    verifyIndexed8("modern",true,false);
    verifyIndexed8("anniversary",false,true);
    auto rgb=makeFixture("rgb565",false,false,true);
    mir2::assets::WilArchive a;
    assert(mir2::assets::loadWilLibraryFiles(rgb.wil,rgb.wix,a));
    mir2::assets::Frame frame;
    assert(mir2::assets::decodeWilImage(a,0,frame));
    assert(frame.rgba[0]==255 && frame.rgba[1]==0 && frame.rgba[2]==0 && frame.rgba[3]==255);
    removeFixture(rgb);
    auto truncated=makeFixture("truncated",false,false,false,true);
    assert(!mir2::assets::loadWilLibraryFiles(truncated.wil,truncated.wix,a));
    removeFixture(truncated);
    return 0;
}
