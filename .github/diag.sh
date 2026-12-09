#!/bin/bash
# Prints parts of the decompiled Minecraft sources so I can check API names.
gradle genSources --no-daemon -q > /tmp/gen.log 2>&1; tail -3 /tmp/gen.log
J=$(find ~/.gradle ~/.cache /home/runner -name '*sources*.jar' 2>/dev/null | grep -i minecraft | grep -iv fabric-api | head -5)
echo "== source jars"; echo "$J"
S=$(echo "$J" | head -1)
mkdir -p /tmp/src && cd /tmp/src && unzip -qo "$S" 'net/minecraft/client/Camera.java' 'net/minecraft/client/renderer/GameRenderer.java' 'net/minecraft/client/renderer/state/CameraRenderState.java' 'com/mojang/blaze3d/platform/Window.java' 'com/mojang/blaze3d/platform/NativeImage.java' 'net/minecraft/world/level/ClipContext.java' 'net/minecraft/client/renderer/entity/state/EntityRenderState.java' 'net/minecraft/client/renderer/entity/state/LivingEntityRenderState.java' 'net/minecraft/client/Minecraft.java' 2>&1 | tail -2
echo "== CameraRenderState"; cat net/minecraft/client/renderer/state/CameraRenderState.java
echo "== Camera"; grep -nE "public .*\(" net/minecraft/client/Camera.java | head -50
echo "== GameRenderer fov/projection"; grep -nE "Fov|fov|rojection" net/minecraft/client/renderer/GameRenderer.java | head -40
echo "== Window"; grep -nE "public .*(handle|getWidth|getHeight|getScreenWidth|getScreenHeight|getX|getY|isFocused|Handle)\(" com/mojang/blaze3d/platform/Window.java
echo "== NativeImage"; grep -nE "public .*(read|getPixel|getWidth|getHeight|getPixels|getPointer|close)\(" com/mojang/blaze3d/platform/NativeImage.java | head -20
echo "== ClipContext"; grep -nE "public ClipContext|enum|CollisionContext" net/minecraft/world/level/ClipContext.java | head
echo "== EntityRenderState fields"; grep -nE "public " net/minecraft/client/renderer/entity/state/EntityRenderState.java | head -30
echo "== Minecraft: window/resource/screen"; grep -nE "public .*(getWindow|getResourceManager|getMainRenderTarget|getCameraEntity)\(|public .* screen;|public .* gameRenderer" net/minecraft/client/Minecraft.java | head
echo "== jars on classpath"; find ~/.gradle -name 'jna*.jar' -o -name 'lwjgl-glfw*.jar' 2>/dev/null | head
