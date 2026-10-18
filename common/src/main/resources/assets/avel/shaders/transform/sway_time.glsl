float avel_swayTime;
bool avel_swayTimeRead;
float avel_readSwayTime() {
    avel_swayTimeRead = true;
    return avel_swayTime;
}
#define frameTimeCounter avel_readSwayTime()
