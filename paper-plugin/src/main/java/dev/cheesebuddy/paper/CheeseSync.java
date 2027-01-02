package dev.cheesebuddy.paper;

import java.nio.ByteBuffer;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.messaging.PluginMessageListener;

/** Passes each player's buddy on to nearby players who also have the mod. */
public class CheeseSync extends JavaPlugin implements PluginMessageListener {
    private static final String CHANNEL = "cheesebuddy:sync";

    @Override
    public void onEnable() {
        getServer().getMessenger().registerIncomingPluginChannel(this, CHANNEL, this);
        getServer().getMessenger().registerOutgoingPluginChannel(this, CHANNEL);
    }

    @Override
    public void onPluginMessageReceived(String channel, Player sender, byte[] data) {
        if (!channel.equals(CHANNEL) || data.length == 0 || data.length > 30000) return;
        // The server adds the sender's id, so nobody can pretend to be someone else.
        byte[] out = ByteBuffer.allocate(16 + data.length)
                .putLong(sender.getUniqueId().getMostSignificantBits())
                .putLong(sender.getUniqueId().getLeastSignificantBits())
                .put(data).array();
        for (Player other : sender.getWorld().getPlayers()) {
            if (other != sender && other.canSee(sender) && other.getListeningPluginChannels().contains(CHANNEL)
                    && other.getLocation().distanceSquared(sender.getLocation()) < 128 * 128) {
                other.sendPluginMessage(this, CHANNEL, out);
            }
        }
    }
}
