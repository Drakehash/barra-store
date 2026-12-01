package org.bukkit.event.player;
import org.bukkit.entity.Player;
public class PlayerJoinEvent { private final Player p; public PlayerJoinEvent(Player p) { this.p = p; } public Player getPlayer() { return p; } }
