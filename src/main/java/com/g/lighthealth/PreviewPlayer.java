package com.g.lighthealth;

import com.mojang.authlib.GameProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.component.ResolvableProfile;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** The "popper" model shown in the settings menu preview. */
public class PreviewPlayer extends RemotePlayer {
	public static final String NAME = "popper";
	private static volatile PlayerSkin loadedSkin;
	private static boolean requested;

	public PreviewPlayer(ClientLevel level) {
		super(level, new GameProfile(UUID.nameUUIDFromBytes(("OfflinePlayer:" + NAME).getBytes(StandardCharsets.UTF_8)), NAME));
		requestSkin();
	}

	private static void requestSkin() {
		if (requested) return;
		requested = true;
		Minecraft mc = Minecraft.getInstance();
		try {
			ResolvableProfile.createUnresolved(NAME)
				.resolveProfile(mc.services().profileResolver())
				.thenCompose(profile -> mc.getSkinManager().get(profile))
				.thenAccept(opt -> opt.ifPresent(skin -> loadedSkin = skin))
				.exceptionally(e -> null);
		} catch (Exception ignored) {
			// No internet or lookup failed: the default skin is used.
		}
	}

	/** Show every outer skin layer (hat, jacket, sleeves, trousers). */
	@Override
	public boolean isModelPartShown(net.minecraft.world.entity.player.PlayerModelPart part) {
		return true;
	}

	@Override
	public PlayerSkin getSkin() {
		PlayerSkin s = loadedSkin;
		return s != null ? s : super.getSkin();
	}
}
