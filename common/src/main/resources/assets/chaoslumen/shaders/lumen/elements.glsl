#ifndef LUMEN_ELEMENTS
#define LUMEN_ELEMENTS

uniform int lumenPackElements;

bool lumen_drawsElement(int element) {
    return (lumenPackElements & element) != 0;
}

#endif
