#version 300 es
precision highp float;

// Portions derived from the AOSP "Fall" live wallpaper (fall.rs drawLeaf).
// Copyright (C) 2009 The Android Open Source Project, Apache License 2.0.
// Modified for OpenGL ES 3.0 by Isyarname, 2026.

in vec2 vUV;
in float vAlpha;

uniform sampler2D uLeafTexture;
uniform float uKeyWhite;   // 1 = white-background sprite sheet, 0 = alpha PNG
uniform vec4 uTint;        // rgb multiplier, a multiplier

out vec4 fragColor;

void main() {
    vec4 tex = texture(uLeafTexture, vUV);

    vec3 col = tex.rgb;
    float shapeAlpha = tex.a;

    if (uKeyWhite > 0.5) {
        float dist = length(vec3(1.0) - tex.rgb);
        float key = smoothstep(0.06, 0.22, dist);
        shapeAlpha = key * tex.a;
        col = clamp((tex.rgb - (1.0 - key)) / max(key, 0.001), 0.0, 1.0);
    }

    float a = shapeAlpha * vAlpha * uTint.a;
    if (a < 0.01) discard;

    fragColor = vec4(col * uTint.rgb, a);
}