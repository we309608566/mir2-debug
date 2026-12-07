#include "engine/assets/MapAsset.h"

#include <array>
#include <cassert>
#include <cstdint>
#include <cstdio>
#include <fstream>
#include <string>
#include <vector>

namespace {
void put16(std::vector<unsigned char>& bytes, size_t offset, uint16_t value) {
    bytes[offset] = static_cast<unsigned char>(value & 0xffu);
    bytes[offset + 1] = static_cast<unsigned char>((value >> 8) & 0xffu);
}

std::string writeFixture(const std::string& suffix, bool truncate = false) {
    const std::string path = "/tmp/mir2-map-asset-" + suffix + ".map";
    std::vector<unsigned char> bytes(52u + 2u * 2u * 12u, 0);
    put16(bytes, 0, 2); // width
    put16(bytes, 2, 2); // height

    // Original Delphi layout: X-major columns, Y-minor rows.
    // Cell (0,0): valid base tile but a closed door.
    // Cell (1,0): valid walkable spawn candidate.
    // Cell (0,1): valid walkable tile.
    // Cell (1,1): blocked by the high bit in the front layer.
    for (size_t cell = 0; cell < 4; ++cell) {
        const size_t off = 52u + cell * 12u;
        put16(bytes, off, 1); // back image index is one-based
    }
    bytes[52u + 6u] = 0x80u; // door marker
    bytes[52u + 7u] = 0x00u; // closed
    put16(bytes, 52u + 3u * 12u + 4u, 0x8001u); // front high bit blocks cell (1,1)

    if (truncate) bytes.resize(52u + 47u);
    std::ofstream out(path, std::ios::binary);
    out.write(reinterpret_cast<const char*>(bytes.data()), static_cast<std::streamsize>(bytes.size()));
    out.close();
    return path;
}
}

int main() {
    using mir2::assets::MapScene;
    using mir2::assets::loadMapAsset;

    const std::string validPath = writeFixture("valid");
    MapScene scene;
    int spawnX = -1;
    int spawnY = -1;
    assert(loadMapAsset(validPath, scene, spawnX, spawnY));
    assert(scene.width == 2 && scene.height == 2 && scene.stride == 12);
    assert(scene.at(0, 0) && scene.at(0, 0)->back == 0);
    assert(scene.at(0, 0)->blocked); // closed door
    assert(scene.at(1, 1) && scene.at(1, 1)->blocked); // front high bit
    assert(scene.at(1, 0) && !scene.at(1, 0)->blocked);
    assert(spawnX == 1 && spawnY == 0);

    const std::string truncatedPath = writeFixture("truncated", true);
    MapScene untouched;
    untouched.width = 77;
    int untouchedX = 8;
    int untouchedY = 9;
    assert(!loadMapAsset(truncatedPath, untouched, untouchedX, untouchedY));
    assert(untouched.width == 77 && untouchedX == 8 && untouchedY == 9);

    std::remove(validPath.c_str());
    std::remove(truncatedPath.c_str());
    std::puts("MapAsset tests passed");
    return 0;
}
