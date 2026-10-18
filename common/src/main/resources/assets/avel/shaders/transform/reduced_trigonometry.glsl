float avel_reduceTurns(float x, out float sign_) {
    float k = floor(x * 0.15915494 + 0.5);
    float r = fma(k, -6.2831855, x);
    r = fma(k, 1.7484555e-7, r);
    r = fma(k, 7.105427e-15, r);
    sign_ = r < 0.0 ? -1.0 : 1.0;
    return abs(r);
}

float avel_sin(float x) {
    float sign_;
    float a = avel_reduceTurns(x, sign_);
    a = a > 1.5707964 ? 3.1415927 - a : a;
    float a2 = a * a;
    float p = 1.6059044e-10;
    p = fma(p, a2, -2.5052108e-8);
    p = fma(p, a2, 2.7557319e-6);
    p = fma(p, a2, -1.9841270e-4);
    p = fma(p, a2, 8.3333333e-3);
    p = fma(p, a2, -1.6666667e-1);
    return sign_ * fma(a * a2, p, a);
}

float avel_cos(float x) {
    float sign_;
    float a = avel_reduceTurns(x, sign_);
    float flip = a > 1.5707964 ? -1.0 : 1.0;
    a = a > 1.5707964 ? 3.1415927 - a : a;
    float a2 = a * a;
    float p = 2.0876757e-9;
    p = fma(p, a2, -2.7557319e-7);
    p = fma(p, a2, 2.4801587e-5);
    p = fma(p, a2, -1.3888889e-3);
    p = fma(p, a2, 4.1666667e-2);
    p = fma(p, a2, -5.0e-1);
    return flip * fma(a2, p, 1.0);
}

vec2 avel_sin(vec2 x) { return vec2(avel_sin(x.x), avel_sin(x.y)); }
vec3 avel_sin(vec3 x) { return vec3(avel_sin(x.x), avel_sin(x.y), avel_sin(x.z)); }
vec4 avel_sin(vec4 x) { return vec4(avel_sin(x.x), avel_sin(x.y), avel_sin(x.z), avel_sin(x.w)); }
vec2 avel_cos(vec2 x) { return vec2(avel_cos(x.x), avel_cos(x.y)); }
vec3 avel_cos(vec3 x) { return vec3(avel_cos(x.x), avel_cos(x.y), avel_cos(x.z)); }
vec4 avel_cos(vec4 x) { return vec4(avel_cos(x.x), avel_cos(x.y), avel_cos(x.z), avel_cos(x.w)); }
