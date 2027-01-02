package dev.cheesebuddy;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerSkin;

/** Repaints a copy of your skin in the colours of the chosen cheese. */
class CheeseSkin {
	/** One repainted skin per player. */
	private static class Entry {
		final Identifier id;
		String source;   // which skin the bytes belong to
		byte[] png;      // null while loading
		CheeseType made; // cheese and strength the registered texture was painted with
		float strength;

		Entry(UUID owner) {
			id = Identifier.fromNamespaceAndPath("cheesebuddy", "dynamic/skin_" + owner);
		}
	}

	private static final Map<UUID, Entry> entries = new HashMap<>();

	/** The repainted skin, or the normal one while it is still loading. */
	static PlayerSkin apply(UUID owner, PlayerSkin skin, Config look) {
		Entry entry = entries.computeIfAbsent(owner, Entry::new);
		String key = skin.body() instanceof ClientAsset.DownloadedTexture downloaded
				? downloaded.url() : skin.body().texturePath().toString();
		if (!key.equals(entry.source)) load(entry, skin.body(), key);
		if (entry.png == null) return skin;
		if ((entry.made != look.type || entry.strength != look.cheeseStrength) && !paint(entry, look)) return skin;
		return new PlayerSkin(new ClientAsset.DownloadedTexture(entry.id, entry.id.toString()),
				skin.cape(), skin.elytra(), skin.model(), skin.secure());
	}

	private static void load(Entry entry, ClientAsset.Texture body, String key) {
		entry.source = key;
		entry.png = null;
		entry.made = null;
		Minecraft client = Minecraft.getInstance();
		if (body instanceof ClientAsset.DownloadedTexture downloaded) {
			HttpRequest request = HttpRequest.newBuilder(URI.create(downloaded.url().replace("http://", "https://"))).build();
			CompletableFuture<HttpResponse<byte[]>> response =
					HttpClient.newHttpClient().sendAsync(request, HttpResponse.BodyHandlers.ofByteArray());
			response.whenComplete((result, error) -> client.execute(() -> {
				if (!key.equals(entry.source)) return;
				if (error == null && result.statusCode() == 200) entry.png = result.body();
				else System.err.println("[cheesebuddy] Could not download a skin: " + error);
			}));
		} else {
			// Default skins ship with the game.
			try (InputStream in = client.getResourceManager().open(body.texturePath())) {
				entry.png = in.readAllBytes();
			} catch (IOException e) {
				System.err.println("[cheesebuddy] Could not read a skin: " + e);
			}
		}
	}

	private static boolean paint(Entry entry, Config look) {
		try {
			entry.strength = look.cheeseStrength;
			NativeImage image = NativeImage.read(new ByteArrayInputStream(entry.png));
			for (int y = 0; y < image.getHeight(); y++) {
				for (int x = 0; x < image.getWidth(); x++) {
					int pixel = image.getPixel(x, y);
					if (pixel >>> 24 == 0) continue;
					image.setPixel(x, y, colour(pixel, look.type, x, y, entry.strength));
				}
			}
			Identifier id = entry.id;
			Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(id::toString, image));
			entry.made = look.type;
			return true;
		} catch (IOException | RuntimeException e) {
			System.err.println("[cheesebuddy] Could not repaint a skin: " + e);
			entry.png = null; // don't retry every frame
			return false;
		}
	}

	private static int colour(int pixel, CheeseType type, int x, int y, float strength) {
		int r = pixel >> 16 & 255, g = pixel >> 8 & 255, b = pixel & 255;
		// Brightness keeps the detail, so even black clothes pick up the cheese colour.
		float shade = 0.5f + 0.6f * (0.3f * r + 0.59f * g + 0.11f * b) / 255;
		int cheese = type.tint;
		if (type.speck != 0 && Math.floorMod(x * 7 + y * 13, 23) == 0) cheese = type.speck;
		return pixel & 0xFF000000
				| mix(r, cheese >> 16 & 255, shade, strength) << 16
				| mix(g, cheese >> 8 & 255, shade, strength) << 8
				| mix(b, cheese & 255, shade, strength);
	}

	private static int mix(int own, int cheese, float shade, float strength) {
		return Math.min(255, Math.round(own * (1 - strength) + cheese * shade * strength));
	}
}
