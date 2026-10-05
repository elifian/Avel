    if (lumenAlphaFunc != LUMEN_ALPHA_FUNC_ALWAYS && !(
            lumenAlphaFunc == LUMEN_ALPHA_FUNC_LESS ? lumen_out_0.a < alphaTestRef
            : lumenAlphaFunc == LUMEN_ALPHA_FUNC_EQUAL ? lumen_out_0.a == alphaTestRef
            : lumenAlphaFunc == LUMEN_ALPHA_FUNC_LEQUAL ? lumen_out_0.a <= alphaTestRef
            : lumenAlphaFunc == LUMEN_ALPHA_FUNC_GREATER ? lumen_out_0.a > alphaTestRef
            : lumenAlphaFunc == LUMEN_ALPHA_FUNC_NOTEQUAL ? lumen_out_0.a != alphaTestRef
            : lumenAlphaFunc == LUMEN_ALPHA_FUNC_GEQUAL ? lumen_out_0.a >= alphaTestRef
            : lumenAlphaFunc == LUMEN_ALPHA_FUNC_VERTEX_ALPHA ? lumen_out_0.a > LUMEN_VERTEX_ALPHA_REFERENCE
            : false)) {
        discard;
    }
