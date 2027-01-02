package dev.cheesebuddy;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerSkin;

/** Repaints a copy of your skin in the colours of the chosen cheese. */
class CheeseSkin {
	private static final Identifier ID = Identifier.fromNamespaceAndPath("cheesebuddy", "dynamic/cheese_skin");
	private static String source;   // which skin the bytes belong to
	private static byte[] png;      // null while loading
	private static CheeseType made; // cheese the registered texture was painted with
	private static float strength;  // and how strongly

	/** The repainted skin, or the normal one while it is still loading. */
	static PlayerSkin apply(PlayerSkin skin, CheeseType type) {
		String key = skin.body() instanceof ClientAsset.DownloadedTexture downloaded
				? downloaded.url() : skin.body().texturePath().toString();
		if (!key.equals(source)) load(skin.body(), key);
		if (png == null) return skin;
		if ((made != type || strength != CheeseBuddy.config.cheeseStrength) && !paint(type)) return skin;
		return new PlayerSkin(new ClientAsset.DownloadedTexture(ID, ID.toString()),
				skin.cape(), skin.elytra(), skin.model(), skin.secure());
	}

	private static void load(ClientAsset.Texture body, String key) {
		source = key;
		png = null;
		made = null;
		Minecraft client = Minecraft.getInstance();
		if (body instanceof ClientAsset.DownloadedTexture downloaded) {
			HttpRequest request = HttpRequest.newBuilder(URI.create(downloaded.url().replace("http://", "https://"))).build();
			CompletableFuture<HttpResponse<byte[]>> response =
					HttpClient.newHttpClient().sendAsync(request, HttpResponse.BodyHandlers.ofByteArray());
			response.whenComplete((result, error) -> client.execute(() -> {
				if (!key.equals(source)) return;
				if (error == null && result.statusCode() == 200) png = result.body();
				else System.err.println("[cheesebuddy] Could not download your skin: " + error);
			}));
		} else {
			// Default skins ship with the game.
			try (InputStream in = client.getResourceManager().open(body.texturePath())) {
				png = in.readAllBytes();
			} catch (IOException e) {
				System.err.println("[cheesebuddy] Could not read your skin: " + e);
			}
		}
	}

	private static boolean paint(CheeseType type) {
		try {
			strength = CheeseBuddy.config.cheeseStrength;
			NativeImage image = NativeImage.read(new ByteArrayInputStream(png));
			for (int y = 0; y < image.getHeight(); y++) {
				for (int x = 0; x < image.getWidth(); x++) {
					int pixel = image.getPixel(x, y);
					if (pixel >>> 24 == 0) continue;
					image.setPixel(x, y, colour(pixel, type, x, y));
				}
			}
			Minecraft.getInstance().getTextureManager().register(ID, new DynamicTexture(ID::toString, image));
			made = type;
			return true;
		} catch (IOException | RuntimeException e) {
			System.err.println("[cheesebuddy] Could not repaint your skin: " + e);
			png = null; // don't retry every frame
			return false;
		}
	}

	private static int colour(int pixel, CheeseType type, int x, int y) {
		int r = pixel >> 16 & 255, g = pixel >> 8 & 255, b = pixel & 255;
		// Brightness keeps the detail, so even black clothes pick up the cheese colour.
		float shade = 0.5f + 0.6f * (0.3f * r + 0.59f * g + 0.11f * b) / 255;
		int cheese = type.tint;
		if (type.speck != 0 && Math.floorMod(x * 7 + y * 13, 23) == 0) cheese = type.speck;
		return pixel & 0xFF000000
				| mix(r, cheese >> 16 & 255, shade) << 16
				| mix(g, cheese >> 8 & 255, shade) << 8
				| mix(b, cheese & 255, shade);
	}

	private static int mix(int own, int cheese, float shade) {
		return Math.min(255, Math.round(own * (1 - strength) + cheese * shade * strength));
	}
}
