package jp.matatabi.torismpshop.util;

import org.bukkit.Bukkit;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/** 🤝 LuckPerms のグループ一覧を読む（ビルドに依存を足さないようにリフレクションで呼ぶ） */
public final class LuckPermsHook {
    private LuckPermsHook() {}

    /** グループ名の一覧。LuckPerms が無い・読めないときは null */
    public static List<String> groups() {
        try {
            for (Class<?> service : Bukkit.getServicesManager().getKnownServices()) {
                if (!service.getName().equals("net.luckperms.api.LuckPerms")) continue;
                RegisteredServiceProvider<?> provider = Bukkit.getServicesManager().getRegistration(service);
                if (provider == null) return null;
                Object manager = service.getMethod("getGroupManager").invoke(provider.getProvider());
                Class<?> managerType = Class.forName("net.luckperms.api.model.group.GroupManager",
                        true, service.getClassLoader());
                Class<?> groupType = Class.forName("net.luckperms.api.model.group.Group",
                        true, service.getClassLoader());
                List<String> names = new ArrayList<>();
                for (Object g : (Collection<?>) managerType.getMethod("getLoadedGroups").invoke(manager)) {
                    names.add((String) groupType.getMethod("getName").invoke(g));
                }
                names.sort(String::compareTo);
                return names;
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            Bukkit.getLogger().warning("[ToriSmpShop] LuckPerms のグループを読めないよ: " + e);
        }
        return null;
    }
}
