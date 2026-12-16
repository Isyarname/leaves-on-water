#version 300 es
precision highp float;

// Portions derived from the AOSP "Fall" live wallpaper (fall.rs, FallRS.java).
// Copyright (C) 2009 The Android Open Source Project, Apache License 2.0.
// Modified for OpenGL ES 3.0 by Isyarname, 2026.

layout(location = 0) in vec2 aQuadPos;   // [-0.5, 0.5]^2
layout(location = 1) in vec4 aLeafPos;   // x, y, scale, angle(deg)
layout(location = 2) in vec4 aLeafUV;    // u1, u2, leafAlpha, shadowAlpha
layout(location = 3) in vec2 aLeafAlt;   // x = altitude (>0 while falling)

uniform float uGlWidth;
uniform float uGlHeight;
uniform float uIsShadow;    // 1 = shadow pass, 0 = leaf pass
uniform float uXOffset;     // homescreen scroll 0..1
uniform float uTexScaleX;   // visible UV width of water (cover mode)

out vec2 vUV;
out float vAlpha;

const float LEAF_SIZE = 0.55;
const float FALL_SCALE = 0.5;

void main() {
    vec2 basePos = aLeafPos.xy;
    float s = aLeafPos.z;
    float r = radians(aLeafPos.w);
    float alt = aLeafAlt.x;

    // Parallax matching water.
    // Water shifts UV by (xOffset - 0.5) * (1 - texScale.x).
    // Convert to world: shift_UV / texScale.x * glWidth.
    float leafShift = (1.0 - uTexScaleX) / max(uTexScaleX, 0.001) * uGlWidth;
    basePos.x -= (uXOffset - 0.5) * leafShift;

    // Perspective-like displacement: leaf in air pushed outward from center.
    // Computed on the already-shifted position (matches rsMatrixTranslate order
    // in fall.rs: translate by -xOffset*2 first, then project).
    vec2 offset = (uIsShadow < 0.5) ? (basePos * alt * FALL_SCALE) : vec2(0.0);

    vec2 q = aQuadPos * 2.0 * LEAF_SIZE * s;
    float c = cos(r), sn = sin(r);
    vec2 qr = vec2(c * q.x - sn * q.y, sn * q.x + c * q.y);
    vec2 worldPos = basePos + offset + qr;

    vec2 su = vec2((worldPos.x + uGlWidth  * 0.5) / uGlWidth,
                   (worldPos.y + uGlHeight * 0.5) / uGlHeight);
    gl_Position = vec4(su * 2.0 - 1.0, 0.0, 1.0);

    vec2 local = aQuadPos + 0.5;
    vUV = vec2(mix(aLeafUV.x, aLeafUV.y, local.x), 1.0 - local.y);
    vAlpha = (uIsShadow > 0.5) ? aLeafUV.w : aLeafUV.z;
}