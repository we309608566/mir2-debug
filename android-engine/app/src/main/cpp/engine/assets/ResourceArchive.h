#pragma once
#include <array>
#include <cstdint>
#include <string>
#include <vector>

namespace mir2::assets {
struct Frame { int w=0,h=0,px=0,py=0; uint32_t sourceIndex=0; std::vector<unsigned char> rgba; };
struct WilArchive { std::string wilPath; uint64_t wilSize=0; uint32_t wilHeader=0,wixHeader=0,recordSize=0,colorCount=256,bytesPerPixel=1; std::vector<uint32_t> offsets; std::array<unsigned char,1024> palette{}; };
bool loadWilLibraryFiles(const std::string& wilPath,const std::string& wixPath,WilArchive& archive);
bool decodeWilImage(const WilArchive& archive,uint32_t index,Frame& out);
} // namespace mir2::assets
