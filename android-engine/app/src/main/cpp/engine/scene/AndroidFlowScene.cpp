#include "AndroidFlowScene.h"

#include <android/log.h>
#include <memory>
#include <string>

#define LOG_TAG "Mir2FlowScene"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)

namespace mir2::android {

AndroidFlowScene::AndroidFlowScene(int sceneId, const char* sceneName)
    : sceneId_(sceneId), sceneName_(sceneName) {
    if (sceneId_ == 1) buildLoginControlTree();
    if (sceneId_ == 2) buildServerSelectControlTree();
    if (sceneId_ == 3) buildCharacterSelectControlTree();
}

void AndroidFlowScene::onEnter() {
    LOGI("ClientEngine scene enter: id=%d name=%s", sceneId_, sceneName_);
}

void AndroidFlowScene::onExit() {
    LOGI("ClientEngine scene exit: id=%d name=%s", sceneId_, sceneName_);
}

void AndroidFlowScene::update(double deltaSeconds) {
    elapsedSeconds_ += deltaSeconds;
}

void AndroidFlowScene::configureLoginPanel(float left, float top, float width, float height) {
    if (!loginPanel_) return;
    loginPanel_->setBounds({left, top, width, height});
    if (account_) account_->setBounds({350.0f - left, 258.0f - top, 112.0f, 16.0f});
    if (password_) password_->setBounds({350.0f - left, 290.0f - top, 112.0f, 16.0f});
}

void AndroidFlowScene::configureLoginButton(int frame, float x, float y, float width, float height) {
    if (sceneId_ != 1 || !loginPanel_) return;
    const std::string id = "TLoginButton[" + std::to_string(frame) + "]";
    auto button = std::make_unique<mir2::Control>(id);
    button->setSpriteFrame("Prguse", frame);
    button->setBounds({x - loginPanel_->bounds().x, y - loginPanel_->bounds().y, width, height});
    button->setFocusable(true);
    button->setOnPointerDown([](mir2::Vec2) { return true; });
    button->setOnClick([]() {});
    loginPanel_->addChild(std::move(button));
    LOGI("Native login control registered: %s bounds=(%.1f,%.1f %.1fx%.1f)",
         id.c_str(), x, y, width, height);
}

void AndroidFlowScene::configureServerPanel(float left, float top, float width, float height) {
    if (!serverPanel_) return;
    serverPanel_->setBounds({left, top, width, height});
}

void AndroidFlowScene::configureServerButton(
    int index, float x, float y, float width, float height, bool visible) {
    if (index < 0 || index >= static_cast<int>(serverButtons_.size()) || !serverPanel_) return;
    auto* button = serverButtons_[static_cast<size_t>(index)];
    button->setBounds({x - serverPanel_->bounds().x, y - serverPanel_->bounds().y, width, height});
    button->setVisible(visible);
}

void AndroidFlowScene::configureServerClose(float x, float y, float width, float height) {
    if (!serverClose_ || !serverPanel_) return;
    serverClose_->setBounds({x - serverPanel_->bounds().x, y - serverPanel_->bounds().y, width, height});
}

void AndroidFlowScene::configureCharacterButton(int index, float x, float y, float width, float height) {
    if (index < 0 || index >= static_cast<int>(characterButtons_.size())) return;
    characterButtons_[static_cast<size_t>(index)]->setBounds({x, y, width, height});
}

void AndroidFlowScene::buildCharacterSelectControlTree() {
    static const char* ids[] = {
        "TSelectChrButton:left", "TSelectChrButton:right", "TSelectChrButton:start",
        "TSelectChrButton:create", "TSelectChrButton:delete", "TSelectChrButton:exit"
    };
    static const int frames[] = {66, 67, 68, 69, 70, 72};
    for (int i = 0; i < 6; ++i) {
        auto button = std::make_unique<mir2::Control>(ids[i]);
        button->setSpriteFrame("Prguse", frames[i]);
        button->setFocusable(true);
        button->setOnPointerDown([](mir2::Vec2) { return true; });
        button->setOnClick([]() {});
        characterButtons_.push_back(button.get());
        root().addChild(std::move(button));
    }
}

void AndroidFlowScene::buildServerSelectControlTree() {
    auto panel = std::make_unique<mir2::Window>("DSelServerDlg");
    panel->setModal(true);
    panel->setBounds({0, 0, 0, 0});
    serverPanel_ = panel.get();
    serverPanel_->setSpriteFrame("WMain", 256);

    for (int i = 0; i < 6; ++i) {
        auto button = std::make_unique<mir2::Control>("DSServer" + std::to_string(i + 1));
        button->setSpriteFrame(i == 0 ? "WMain2" : "WMain", i == 0 ? 2 : 79);
        button->setVisible(false);
        button->setFocusable(true);
        button->setOnPointerDown([](mir2::Vec2) { return true; });
        button->setOnClick([]() {});
        serverButtons_.push_back(button.get());
        serverPanel_->addChild(std::move(button));
    }

    auto close = std::make_unique<mir2::Control>("DSSrvClose");
    close->setSpriteFrame("WMain", 64);
    close->setFocusable(true);
    close->setOnPointerDown([](mir2::Vec2) { return true; });
    close->setOnClick([]() {});
    serverClose_ = close.get();
    serverPanel_->addChild(std::move(close));
    root().addChild(std::move(panel));
}

void AndroidFlowScene::buildLoginControlTree() {
    auto panel = std::make_unique<mir2::Window>("DLogin");
    panel->setModal(true);
    panel->setBounds({0, 0, 0, 0});
    loginPanel_ = panel.get();
    loginPanel_->setSpriteFrame("Prguse", 60);

    auto account = std::make_unique<mir2::Control>("TAccountEdit");
    account->setFocusable(true);
    account->setBounds({0, 0, 0, 0});
    account->setOnPointerDown([](mir2::Vec2) { return true; });
    account_ = account.get();

    auto password = std::make_unique<mir2::Control>("TPasswordEdit");
    password->setFocusable(true);
    password->setBounds({0, 0, 0, 0});
    password->setOnPointerDown([](mir2::Vec2) { return true; });
    password_ = password.get();

    loginPanel_->addChild(std::move(account));
    loginPanel_->addChild(std::move(password));
    root().addChild(std::move(panel));
}

} // namespace mir2::android
