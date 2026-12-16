package dev.barrapvp.bounty;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.lang.reflect.Method;

/** Talks to Vault's Economy through reflection, so the plugin builds without the Vault API jar. */
final class VaultEco {
    private final Object eco;
    private final Method has, withdraw, deposit, success, balance;

    private VaultEco(Object eco, Method has, Method withdraw, Method deposit, Method success, Method balance) {
        this.eco = eco; this.has = has; this.withdraw = withdraw; this.deposit = deposit; this.success = success; this.balance = balance;
    }

    double balance(OfflinePlayer p) {
        try { return (double) balance.invoke(eco, p); } catch (ReflectiveOperationException e) { return 0; }
    }

    static VaultEco find() {
        try {
            Class<?> ecoClass = Class.forName("net.milkbowl.vault.economy.Economy");
            @SuppressWarnings({"unchecked", "rawtypes"})
            RegisteredServiceProvider<?> rsp = Bukkit.getServicesManager().getRegistration((Class) ecoClass);
            if (rsp == null) return null;
            Object eco = rsp.getProvider();
            Method has = ecoClass.getMethod("has", OfflinePlayer.class, double.class);
            Method withdraw = ecoClass.getMethod("withdrawPlayer", OfflinePlayer.class, double.class);
            Method deposit = ecoClass.getMethod("depositPlayer", OfflinePlayer.class, double.class);
            Method success = Class.forName("net.milkbowl.vault.economy.EconomyResponse").getMethod("transactionSuccess");
            Method balance = ecoClass.getMethod("getBalance", OfflinePlayer.class);
            return new VaultEco(eco, has, withdraw, deposit, success, balance);
        } catch (ReflectiveOperationException | LinkageError e) {
            return null;
        }
    }

    boolean has(OfflinePlayer p, double amount) {
        try { return (boolean) has.invoke(eco, p, amount); } catch (ReflectiveOperationException e) { return false; }
    }

    boolean withdraw(OfflinePlayer p, double amount) {
        try { return (boolean) success.invoke(withdraw.invoke(eco, p, amount)); } catch (ReflectiveOperationException e) { return false; }
    }

    boolean deposit(OfflinePlayer p, double amount) {
        try { return (boolean) success.invoke(deposit.invoke(eco, p, amount)); } catch (ReflectiveOperationException e) { return false; }
    }
}
