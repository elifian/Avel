#ifndef AVEL_ELEMENTS
#define AVEL_ELEMENTS

uniform int avelPackElements;

bool avel_drawsElement(int element) {
    return (avelPackElements & element) != 0;
}

#endif
