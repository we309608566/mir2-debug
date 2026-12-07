#include "MapAsset.h"
#include <algorithm>
#include <cstdlib>
#include <fstream>
#include <limits>
#include <utility>

namespace mir2::assets {
namespace {
uint16_t readU16(const unsigned char* p) {
 return static_cast<uint16_t>(p[0] | (uint16_t(p[1]) << 8));
}
bool readExact(std::ifstream& file,unsigned char* dst,size_t size) {
 if(size==0)return true;
 file.read(reinterpret_cast<char*>(dst),static_cast<std::streamsize>(size));
 return file.gcount()==static_cast<std::streamsize>(size);
}
}
bool loadMapAsset(const std::string& path,MapScene& out,int& spawnX,int& spawnY) {
 std::ifstream file(path,std::ios::binary);
 if(!file.good())return false;
 file.seekg(0,std::ios::end);
 const auto end=file.tellg();
 if(end<0)return false;
 const uint64_t size=static_cast<uint64_t>(end);
 if(size<52||size>128ull*1024ull*1024ull)return false;
 file.seekg(0,std::ios::beg);
 std::vector<unsigned char> bytes(static_cast<size_t>(size));
 if(!readExact(file,bytes.data(),bytes.size()))return false;
 const int width=readU16(bytes.data()),height=readU16(bytes.data()+2);
 if(width<1||height<1||width>2048||height>2048)return false;
 const uint64_t cellCount=uint64_t(width)*uint64_t(height);
 const uint64_t payload=size-52;
 if(payload%cellCount!=0)return false;
 const int stride=static_cast<int>(payload/cellCount);
 if(stride!=12)return false;
 MapScene parsed;
 parsed.width=width;parsed.height=height;parsed.stride=stride;parsed.path=path;
 parsed.cells.resize(static_cast<size_t>(cellCount));
 size_t offset=52;
 for(int x=0;x<width;x++)for(int y=0;y<height;y++) {
  const uint16_t rawBack=readU16(bytes.data()+offset);
  const uint16_t rawMiddle=readU16(bytes.data()+offset+2);
  const uint16_t rawFront=readU16(bytes.data()+offset+4);
  MapCell cell;
  auto imageIndex=[](uint16_t raw){const int n=int(raw&0x7fffu);return n>0?n-1:-1;};
  cell.back=imageIndex(rawBack);cell.middle=imageIndex(rawMiddle);cell.front=imageIndex(rawFront);
  cell.doorIndex=int(bytes[offset+6]);cell.doorOffset=int(bytes[offset+7]);
  cell.animationFrames=int(bytes[offset+8]&0x7fu);
  cell.blend=(bytes[offset+8]&0x80u)!=0;
  cell.animationTick=int(bytes[offset+9]);
  cell.frontArea=int(bytes[offset+10]);cell.light=int(bytes[offset+11]);
  const bool closedDoor=(cell.doorIndex&0x80)!=0&&(cell.doorOffset&0x80)==0;
  cell.blocked=((rawBack&0x8000u)!=0)||((rawFront&0x8000u)!=0)||closedDoor;
  parsed.cells[size_t(x)*size_t(height)+size_t(y)]=cell;
  offset+=static_cast<size_t>(stride);
 }
 const int centerX=width/2,centerY=height/2;
 int bestX=-1,bestY=-1,bestScore=std::numeric_limits<int>::max();
 for(int y=0;y<height;y++)for(int x=0;x<width;x++) {
  const MapCell* candidate=parsed.at(x,y);
  if(!candidate||candidate->blocked||candidate->back<0)continue;
  const int distance=std::abs(x-centerX)+std::abs(y-centerY);
  const int score=distance*100+(candidate->front>=0?20:0)+(candidate->middle>=0?5:0);
  if(score<bestScore){bestScore=score;bestX=x;bestY=y;}
 }
 if(bestX<0)return false;
 out=std::move(parsed);spawnX=bestX;spawnY=bestY;
 return true;
}
} // namespace mir2::assets
