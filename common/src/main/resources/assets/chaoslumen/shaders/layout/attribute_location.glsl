#if __VERSION__ >= 330
#define LUMEN_ATTRIBUTE_LOCATION(index) layout(location = index)
#else
#define LUMEN_ATTRIBUTE_LOCATION(index)
#endif
