    if (avelAlphaFunc != AVEL_ALPHA_FUNC_ALWAYS && !(
            avelAlphaFunc == AVEL_ALPHA_FUNC_LESS ? avel_out_0.a < alphaTestRef
            : avelAlphaFunc == AVEL_ALPHA_FUNC_EQUAL ? avel_out_0.a == alphaTestRef
            : avelAlphaFunc == AVEL_ALPHA_FUNC_LEQUAL ? avel_out_0.a <= alphaTestRef
            : avelAlphaFunc == AVEL_ALPHA_FUNC_GREATER ? avel_out_0.a > alphaTestRef
            : avelAlphaFunc == AVEL_ALPHA_FUNC_NOTEQUAL ? avel_out_0.a != alphaTestRef
            : avelAlphaFunc == AVEL_ALPHA_FUNC_GEQUAL ? avel_out_0.a >= alphaTestRef
            : avelAlphaFunc == AVEL_ALPHA_FUNC_VERTEX_ALPHA ? avel_out_0.a > AVEL_VERTEX_ALPHA_REFERENCE
            : false)) {
        discard;
    }
