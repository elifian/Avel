#ifndef LIB_SPARKS
#define LIB_SPARKS

#include "/lib/common.glsl"

const int SPARK_LIMIT = 64;
const float SPARK_CYCLE = 2.5;
const float SPARK_RISE = 3.0;

buffer lavaSparks {
    uint sparkCount[2];
    uint sparkPadding[2];
    vec4 sparks[SPARK_LIMIT];
};

#endif
