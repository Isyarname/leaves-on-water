// Portions of this file are derived from the AOSP "Fall" live wallpaper:
//   packages/wallpapers/Basic/src/com/android/wallpaper/fall/FallRS.java
//   (embedded vertex shader "PvWater", addDrop())
//
// Copyright (C) 2009 The Android Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License");
// you may not use this file except in compliance with the License.
// You may obtain a copy of the License at
//
//      http://www.apache.org/licenses/LICENSE-2.0
//
// Unless required by applicable law or agreed to in writing, software
// distributed under the License is distributed on an "AS IS" BASIS,
// WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
// See the License for the specific language governing permissions and
// limitations under the License.
//
// Modified for OpenGL ES 3.0 by Isyarname, 2026.

#version 300 es
precision highp float;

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

uniform vec2 uMeshSize;   // (wResolution, hResolution) — число КЛЕТОК
uniform vec2 uTexScale;   // cover-масштаб для UV

out vec2 vTexCoords;

vec2 addDrop(vec4 d, vec2 pos) {
    vec2 delta = d.xy - pos;               // в клетках меша
    float dist = length(delta);
    if (dist < d.w) {
        float amp = d.z * dist / (d.w * d.w) * sin(d.w - dist);
        return delta * amp;                 // в клетках меша
    }
    return vec2(0.0);
}

void main() {
    // screenUV ∈ [0,1] по обеим осям — меш теперь ровно на экране
    vec2 screenUV = (aPosition + 1.0) * 0.5;

    // UV текстуры с cover-масштабом
    vTexCoords = (screenUV - 0.5) * uTexScale + 0.5;

    // Позиция капли в клетках меша — та же система, что в addDrop()
    vec2 dropPos = screenUV * uMeshSize;

    // Суммарное смещение в клетках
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

    // Клетки → UV по каждой оси. Т.к. клетки квадратные в пикселях,
    // смещение в пикселях получается одинаковым по X и Y — волна круглая.
    vTexCoords += disp / uMeshSize;

    gl_Position = vec4(aPosition, 0.0, 1.0);
}