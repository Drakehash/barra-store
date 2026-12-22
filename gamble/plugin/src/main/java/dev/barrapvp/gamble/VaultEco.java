package dev.barrapvp.gamble;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/** Pays money through Vault's Economy using reflection, so the plugin builds and loads without the Vault jar. */
final class VaultEco {
    private final Object eco;
    private final Method deposit, withdraw, balance, success;

    private VaultEco(Object eco, Method deposit, Method withdraw, Method balance, Method success) {
        this.eco = eco;
        this.deposit = deposit;
        this.withdraw = withdraw;
        this.balance = balance;
        this.success = success;
    }

    /** The server's economy, or null when Vault or an economy plugin isn't there (yet). */
    static VaultEco find() { return find(null); }

    /**
     * Looks the economy up again. Economy plugins can be reloaded or replaced while the server runs, so a remembered one may be stale: when
     * the registered provider is still the same object, {@code known} is returned as it is, otherwise a new one is made (or null when there is none).
     */
    static VaultEco find(VaultEco known) {
        try {
            Class<?> ecoClass = Class.forName("net.milkbowl.vault.economy.Economy");
            @SuppressWarnings({"unchecked", "rawtypes"})
            RegisteredServiceProvider<?> rsp = Bukkit.getServicesManager().getRegistration((Class) ecoClass);
            if (rsp == null) return null;
            Object eco = rsp.getProvider();
            if (eco == null) return null;
            if (known != null && known.eco == eco) return known;
            Method deposit = ecoClass.getMethod("depositPlayer", OfflinePlayer.class, double.class);
            Method withdraw = ecoClass.getMethod("withdrawPlayer", OfflinePlayer.class, double.class);
            Method balance = ecoClass.getMethod("getBalance", OfflinePlayer.class);
            Method success = Class.forName("net.milkbowl.vault.economy.EconomyResponse").getMethod("transactionSuccess");
            return new VaultEco(eco, deposit, withdraw, balance, success);
        } catch (ReflectiveOperationException | LinkageError e) {
            return null;
        }
    }

    /**
     * true only when the economy says the money was paid. When the economy plugin itself throws, that is passed on (the caller logs it
     * and gives the items back), so a broken economy never looks like "no economy".
     */
    boolean deposit(OfflinePlayer player, double amount) {
        try {
            Object response = deposit.invoke(eco, player, amount);
            return response != null && Boolean.TRUE.equals(success.invoke(response));
        } catch (InvocationTargetException e) {
            throw new IllegalStateException("the economy plugin threw an error while paying " + player.getName(), e.getCause());
        } catch (ReflectiveOperationException | ClassCastException e) {
            throw new IllegalStateException("could not talk to the economy plugin", e);
        }
    }

    /** Takes money. true only when the economy says it was taken (so a player without enough money gets false). Errors are passed on like in {@link #deposit}. */
    boolean withdraw(OfflinePlayer player, double amount) {
        try {
            Object response = withdraw.invoke(eco, player, amount);
            return response != null && Boolean.TRUE.equals(success.invoke(response));
        } catch (InvocationTargetException e) {
            throw new IllegalStateException("the economy plugin threw an error while charging " + player.getName(), e.getCause());
        } catch (ReflectiveOperationException | ClassCastException e) {
            throw new IllegalStateException("could not talk to the economy plugin", e);
        }
    }

    /** What the player has, in dollars. */
    double balance(OfflinePlayer player) {
        try {
            Object value = balance.invoke(eco, player);
            return value instanceof Number n ? n.doubleValue() : 0;
        } catch (InvocationTargetException e) {
            throw new IllegalStateException("the economy plugin threw an error while reading the balance of " + player.getName(), e.getCause());
        } catch (ReflectiveOperationException | ClassCastException e) {
            throw new IllegalStateException("could not talk to the economy plugin", e);
        }
    }
}
