package com.hollow.client;

import com.hollow.HollowMod;
import com.mojang.blaze3d.platform.NativeImage;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.common.NeoForge;

// A fake freeze with a glitch: the held picture, green code and red shapes. The game keeps running safely.
public class ScreenFreeze {
    // one letter per tick, measured from the player's video: N normal, G green code, R red
    private static final String PATTERN =
        "NRRNNGGGGGRNNNNRNRRRGNNNNRRRRRGNRNNGGRGNNGGGGGGGGGRRNGGNNGGRRRRGGGNGGGGNNNGGGGGGGGGRRRNNNRRRNGGRGRRGNNN";
    private static final String SYMBOLS = "()[]{}|<>=+*^~!?1237:;.,-_/\\";
    private static final ResourceLocation NORMAL = ResourceLocation.fromNamespaceAndPath(HollowMod.ID, "frozen");
    private static final ResourceLocation RED = ResourceLocation.fromNamespaceAndPath(HollowMod.ID, "frozen_red");
    private static int width, height;
    private static boolean frozen;
    private static long start;
    private static char[][] code;
    private static SoundInstance sound;

    private static boolean active() {
        var player = Minecraft.getInstance().player;
        return player != null && player.hasEffect(HollowMod.FREEZE);
    }

    private static void capture(Minecraft mc, GuiGraphics g) {
        NativeImage picture = Screenshot.takeScreenshot(mc.getMainRenderTarget());
        width = picture.getWidth();
        height = picture.getHeight();
        NativeImage red = new NativeImage(width, height, false);
        for (int x = 0; x < width; x++) {
            for (int y = 0; y < height; y++) {
                red.setPixelRGBA(x, y, light(picture.getPixelRGBA(x, y)) > 105 ? 0xFF0014F0 : 0xFF000000);   // ABGR
            }
        }
        var random = new Random();
        code = new char[g.guiWidth() / 6 + 1][g.guiHeight() / 9 + 1];
        for (int x = 0; x < code.length; x++) {
            for (int y = 0; y < code[0].length; y++) {
                int px = Math.min(width - 1, x * 6 * width / g.guiWidth());
                int py = Math.min(height - 1, y * 9 * height / g.guiHeight());
                int bright = light(picture.getPixelRGBA(px, py));
                code[x][y] = bright < 55 || random.nextInt(255) > bright + 60 ? ' '
                    : SYMBOLS.charAt(random.nextInt(SYMBOLS.length()));
            }
        }
        mc.getTextureManager().register(NORMAL, new DynamicTexture(picture));
        mc.getTextureManager().register(RED, new DynamicTexture(red));
        sound = SimpleSoundInstance.forUI(HollowMod.GLITCH.get(), 1.0F, 1.0F);
        mc.getSoundManager().play(sound);
        start = mc.level.getGameTime();
        frozen = true;
    }

    private static int light(int abgr) {
        return ((abgr & 255) * 3 + (abgr >> 8 & 255) * 6 + (abgr >> 16 & 255)) / 10;
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener((RenderGuiEvent.Pre event) -> {
            Minecraft mc = Minecraft.getInstance();
            if (!active()) {
                if (frozen && sound != null) mc.getSoundManager().stop(sound);
                frozen = false;
                return;
            }
            var g = event.getGuiGraphics();
            if (!frozen) capture(mc, g);
            char type = PATTERN.charAt((int) Math.floorMod(mc.level.getGameTime() - start, (long) PATTERN.length()));
            // the game's "Hide Lightning Flashes" option stops the flickering
            if (mc.options.hideLightningFlash().get()) type = 'G';
            if (type == 'G') {
                g.fill(0, 0, g.guiWidth(), g.guiHeight(), 0xFF000000);
                for (int x = 0; x < code.length; x++) {
                    for (int y = 0; y < code[0].length; y++) {
                        if (code[x][y] != ' ') g.drawString(mc.font, String.valueOf(code[x][y]), x * 6, y * 9, 0x7CFC8A, false);
                    }
                }
            } else {
                g.blit(type == 'R' ? RED : NORMAL, 0, 0, g.guiWidth(), g.guiHeight(), 0, 0, width, height, width, height);
            }
            event.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((MovementInputUpdateEvent event) -> {
            if (!active()) return;
            var input = event.getInput();
            input.forwardImpulse = 0;
            input.leftImpulse = 0;
            input.jumping = false;
            input.shiftKeyDown = false;
        });
    }
}
