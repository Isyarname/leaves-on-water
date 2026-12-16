#version 300 es
precision highp float;

// Portions derived from the AOSP "Fall" live wallpaper (FallRS.java PvWater).
// Copyright (C) 2009 The Android Open Source Project, Apache License 2.0.
// Modified for OpenGL ES 3.0 by Isyarname, 2026.

layout(location = 0) in vec2 aPosition;

uniform vec4 uDrop01;
uniform vec4 uDrop02;
uniform vec4 uDrop03;
uniform vec4 uDrop04;
uniform vec4 uDrop05;
uniform vec4 uDrop06;
uniform vec4 uDrop07;
uniform vec4 uDrop08;
uniform vec4 uDrop09;
uniform vec4 uDrop10;

uniform vec2 uMeshSize;   // number of CELLS
uniform vec2 uTexScale;   // cover scale for UV
uniform float uXOffset;   // homescreen scroll 0..1

out vec2 vTexCoords;

vec2 addDrop(vec4 d, vec2 pos) {
    vec2 delta = d.xy - pos;
    float dist = length(delta);
    if (dist < d.w) {
        float amp = d.z * dist / (d.w * d.w) * sin(d.w - dist);
        return delta * amp;
    }
    return vec2(0.0);
}

void main() {
    vec2 screenUV = (aPosition + 1.0) * 0.5;

    // Cover-mode UV (centered)
    vTexCoords = (screenUV - 0.5) * uTexScale + 0.5;

    // Water parallax: show left edge at xOffset=0, right edge at xOffset=1.
    // Visible UV width is uTexScale.x, so shift per xOffset is (1 - uTexScale.x).
    vTexCoords.x += (uXOffset - 0.5) * (1.0 - uTexScale.x);

    // World-space speed per xOffset in screens: (1 - texScale.x)/texScale.x.
    // At texScale.x = 0.5 (original pond) this is exactly 1, matching fall.rs.
    float dropSpeed = (1.0 - uTexScale.x) / max(uTexScale.x, 0.001);

    // Ripple coordinates in world space; leaves scroll at the same speed.
    vec2 dropPos = (screenUV + vec2(uXOffset * dropSpeed, 0.0)) * uMeshSize;

    vec2 disp = addDrop(uDrop01, dropPos)
              + addDrop(uDrop02, dropPos)
              + addDrop(uDrop03, dropPos)
              + addDrop(uDrop04, dropPos)
              + addDrop(uDrop05, dropPos)
              + addDrop(uDrop06, dropPos)
              + addDrop(uDrop07, dropPos)
              + addDrop(uDrop08, dropPos)
              + addDrop(uDrop09, dropPos)
              + addDrop(uDrop10, dropPos);

    vTexCoords += disp / uMeshSize;

    gl_Position = vec4(aPosition, 0.0, 1.0);
}