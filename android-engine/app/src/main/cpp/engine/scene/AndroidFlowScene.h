#pragma once

#include "../../EngineCore.h"

#include <string>
#include <vector>

namespace mir2::android {

class AndroidFlowScene final : public mir2::Scene {
public:
    AndroidFlowScene(int sceneId, const char* sceneName);

    void onEnter() override;
    void onExit() override;
    void update(double deltaSeconds) override;

    void configureLoginPanel(float left, float top, float width, float height);
    void configureLoginButton(int frame, float x, float y, float width, float height);
    void configureServerPanel(float left, float top, float width, float height);
    void configureServerButton(int index, float x, float y, float width, float height, bool visible);
    void configureServerClose(float x, float y, float width, float height);
    void configureCharacterButton(int index, float x, float y, float width, float height);

private:
    void buildLoginControlTree();
    void buildServerSelectControlTree();
    void buildCharacterSelectControlTree();

    int sceneId_;
    const char* sceneName_;
    double elapsedSeconds_ = 0.0;
    mir2::Window* loginPanel_ = nullptr;
    mir2::Control* account_ = nullptr;
    mir2::Control* password_ = nullptr;
    mir2::Window* serverPanel_ = nullptr;
    std::vector<mir2::Control*> serverButtons_;
    mir2::Control* serverClose_ = nullptr;
    std::vector<mir2::Control*> characterButtons_;
};

} // namespace mir2::android
