package org.bukkit.entity;
import java.util.*;
import org.bukkit.command.CommandSender;
import org.bukkit.inventory.PlayerInventory;
public class Player implements CommandSender {
    public final Set<String> perms = new HashSet<>(); public final List<String> msgs = new ArrayList<>();
    public final PlayerInventory inv = new PlayerInventory(); public String pack; public byte[] packHash; public boolean packForce;
    public boolean hasPermission(String p) { return perms.contains(p); }
    public PlayerInventory getInventory() { return inv; }
    public void sendMessage(String m) { msgs.add(m); }
    public void setResourcePack(String url, byte[] hash, boolean force) { pack = url; packHash = hash; packForce = force; }
}
