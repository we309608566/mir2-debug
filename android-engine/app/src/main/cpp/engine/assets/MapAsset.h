#pragma once
#include <cstddef>
#include <cstdint>
#include <string>
#include <vector>

namespace mir2::assets {
struct MapCell {
 int back=-1,middle=-1,front=-1,frontArea=0,doorIndex=0,doorOffset=0;
 int animationFrames=0,animationTick=0,light=0;
 bool blend=false,blocked=false;
};
struct MapScene {
 int width=0,height=0,stride=0;
 std::string path;
 std::vector<MapCell> cells;
 const MapCell* at(int x,int y) const {
  if(x<0||y<0||x>=width||y>=height)return nullptr;
  return &cells[size_t(x)*size_t(height)+size_t(y)];
 }
};
// Parses the original 52-byte MAP header followed by 12-byte cells in X-major/Y-minor order.
// spawnX/spawnY are only a walkable local fallback; authoritative character spawn must override them.
bool loadMapAsset(const std::string& path,MapScene& out,int& spawnX,int& spawnY);
} // namespace mir2::assets
