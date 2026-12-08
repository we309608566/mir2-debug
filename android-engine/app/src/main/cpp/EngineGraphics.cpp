#include "EngineCore.h"

#include <GLES2/gl2.h>

namespace mir2 {

void GraphicsProgramSet::replace(std::uint32_t solid, std::uint32_t textured,
                                int solidPosition, int solidColor,
                                int texturePosition, int textureUv, int textureSampler) {
    release();
    solid_ = solid;
    textured_ = textured;
    solidPosition_ = solidPosition;
    solidColor_ = solidColor;
    texturePosition_ = texturePosition;
    textureUv_ = textureUv;
    textureSampler_ = textureSampler;
}

void GraphicsProgramSet::abandon() {
    solid_ = 0;
    textured_ = 0;
    solidPosition_ = solidColor_ = -1;
    texturePosition_ = textureUv_ = textureSampler_ = -1;
}

void GraphicsProgramSet::release() {
    if (solid_ != 0) glDeleteProgram(static_cast<GLuint>(solid_));
    if (textured_ != 0) glDeleteProgram(static_cast<GLuint>(textured_));
    abandon();
}

} // namespace mir2
