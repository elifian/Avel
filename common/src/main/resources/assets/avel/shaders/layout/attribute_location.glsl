#if __VERSION__ >= 330
#define AVEL_ATTRIBUTE_LOCATION(index) layout(location = index)
#else
#define AVEL_ATTRIBUTE_LOCATION(index)
#endif
