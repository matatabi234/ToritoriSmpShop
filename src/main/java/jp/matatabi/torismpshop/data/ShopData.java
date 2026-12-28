package jp.matatabi.torismpshop.data;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import java.util.*;

/**
 * 商品（トレード）1個を表すクラス
 */
public class ShopData {

    private final String id;
    private final String ownerName;
    private final UUID ownerUuid;
    private final long createdAt;
    private final List<TradeItem> payItems;
    private final List<TradeItem> receiveItems;

    // ===== 追加設定（編集しても引き継ぐ）=====
    private boolean enabled = true;        // false = 一時停止中
    private int limitPerPlayer = 0;        // 1人あたりの回数上限（0 = 無制限）
    private int cooldownSec = 0;           // 同じ人の再利用までの秒数（0 = なし）

    private boolean limitOn = false;
    private boolean cooldownOn = false;

    private boolean bulk = false;          // まとめて取引を許可するか
    private boolean confirm = false;       // 金額に関係なく毎回確認するか
    public boolean isBulk() { return bulk; }
    public void setBulk(boolean v) { this.bulk = v; }
    public boolean isConfirm() { return confirm; }
    public void setConfirm(boolean v) { this.confirm = v; }

    private String name = "";
    private String category = "";

    public String getName() { return name; }
    public void setName(String v) { this.name = v == null ? "" : v.replace("§", "").trim(); }
    public String getCategory() { return category; }
    public void setCategory(String v) { this.category = v == null ? "" : v; }
    /** 表示用の名前（未設定なら「取引 #xxxxxxxx」） */
    public String label() {
        return name.isEmpty() ? "取引 #" + id.substring(0, Math.min(8, id.length())) : name;
    }

    public boolean isLimitOn() { return limitOn; }
    public boolean isCooldownOn() { return cooldownOn; }
    public void setLimitOn(boolean on) {
        this.limitOn = on;
        if (on && limitPerPlayer <= 0) limitPerPlayer = 1;
    }
    public void setCooldownOn(boolean on) {
        this.cooldownOn = on;
        if (on && cooldownSec <= 0) cooldownSec = 60;
    }
    /** 実際に効く回数上限（0 = 無制限） */
    public int effectiveLimit() { return limitOn ? limitPerPlayer : 0; }
    /** 実際に効くクールダウン秒（0 = なし） */
    public int effectiveCooldown() { return cooldownOn ? cooldownSec : 0; }

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public int getLimitPerPlayer() { return limitPerPlayer; }
    public void setLimitPerPlayer(int v) { this.limitPerPlayer = Math.max(0, v); }
    public int getCooldownSec() { return cooldownSec; }
    public void setCooldownSec(int v) { this.cooldownSec = Math.max(0, v); }

    /** 編集で作り直すときに、追加設定を引き継ぐ */
    public ShopData copySettingsFrom(ShopData old) {
        this.enabled = old.enabled;
        this.bulk = old.bulk;
        this.confirm = old.confirm;
        this.name = old.name;
        this.category = old.category;
        this.limitPerPlayer = old.limitPerPlayer;
        this.cooldownSec = old.cooldownSec;
        this.limitOn = old.limitOn;
        this.cooldownOn = old.cooldownOn;
        return this;
    }

    private void putSettings(Map<String, Object> m) {
        m.put("enabled", enabled);
        m.put("bulk", bulk);
        m.put("confirm", confirm);
        m.put("name", name);
        m.put("category", category);
        m.put("limit_per_player", limitPerPlayer);
        m.put("cooldown_sec", cooldownSec);
        m.put("limit_on", limitOn);
        m.put("cooldown_on", cooldownOn);
    }

    private static ShopData withSettings(ShopData d, Map<String, Object> m) {
        if (m.get("bulk") instanceof Boolean bk) d.bulk = bk;
        if (m.get("confirm") instanceof Boolean cf) d.confirm = cf;
        if (m.get("name") instanceof String s1) d.name = s1;
        if (m.get("category") instanceof String s2) d.category = s2;
        Object e = m.get("enabled");
        if (e instanceof Boolean b) d.enabled = b;
        Object l = m.get("limit_per_player");
        if (l instanceof Number n) d.setLimitPerPlayer(n.intValue());
        Object c = m.get("cooldown_sec");
        if (c instanceof Number n) d.setCooldownSec(n.intValue());
        // ON/OFF が保存されていない旧データは、値があれば ON
        d.limitOn = m.get("limit_on") instanceof Boolean on ? on : d.limitPerPlayer > 0;
        d.cooldownOn = m.get("cooldown_on") instanceof Boolean on2 ? on2 : d.cooldownSec > 0;
        return d;
    }

    public ShopData(String id, String ownerName, UUID ownerUuid, long createdAt,
                    List<TradeItem> payItems, List<TradeItem> receiveItems) {
        this.id = id;
        this.ownerName = ownerName;
        this.ownerUuid = ownerUuid;
        this.createdAt = createdAt;
        this.payItems = payItems;
        this.receiveItems = receiveItems;
    }

    // ===== Getter =====
    public String getId() {
        return id;
    }

    public String getOwnerName() {
        return ownerName;
    }

    public UUID getOwnerUuid() {
        return ownerUuid;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public List<TradeItem> getPayItems() {
        return payItems;
    }

    public List<TradeItem> getReceiveItems() {
        return receiveItems;
    }

    /** 複製を作る。内容を直してから出せるように、停止中で作る */
    public ShopData duplicate(Player player) {
        ShopData copy = new ShopData(UUID.randomUUID().toString(), player.getName(), player.getUniqueId(),
                System.currentTimeMillis(), copyItems(payItems), copyItems(receiveItems)).copySettingsFrom(this);
        copy.enabled = false;
        if (!name.isEmpty()) {
            String base = name.length() > 18 ? name.substring(0, 18) : name;
            copy.name = base + " (コピー)";
        }
        return copy;
    }

    private static List<TradeItem> copyItems(List<TradeItem> items) {
        List<TradeItem> out = new ArrayList<>();
        for (TradeItem t : items) {
            out.add(t.isMoney() ? TradeItem.money(t.getMoney()) : new TradeItem(t.getItemStack(), t.getAmount()));
        }
        return out;
    }

    /** 全員の取引を管理できる権限 */
    public static final String PERM_MANAGE_ALL = "torismpshop.torishop.admin.manageall";

    /** 自分の取引 or manageall 権限があれば編集・削除できる */
    public boolean canManage(Player player) {
        return ownerUuid.equals(player.getUniqueId()) || player.hasPermission(PERM_MANAGE_ALL);
    }

    /** 内容の署名（取引画面を開いたあとに編集されたか検知する） */
    public String signature() {
        StringBuilder sb = new StringBuilder("P[");
        for (TradeItem t : payItems) sb.append(t.signature()).append(';');
        sb.append("]R[");
        for (TradeItem t : receiveItems) sb.append(t.signature()).append(';');
        return sb.append(']').append(bulk ? "B" : "").toString();
    }

    /**
     * YAML保存用に Map に変換
     */
    public Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", id);
        map.put("owner", ownerName);
        map.put("owner_uuid", ownerUuid.toString());
        map.put("created_at", createdAt);

        // 💡 既存のリストを Map に変換するループをシンプルにする
        map.put("pay", payItems);       // ConfigurationSerializable が自動でリストをMap化する
        map.put("receive", receiveItems);
        putSettings(map);

        return map;
    }

    /**
     * /**
     * YAMLから読み込み用（後で /torishop reload で使う）
     */
    public static ShopData fromSection(ConfigurationSection section) {
        String id = section.getString("id");
        String ownerName = section.getString("owner");
        UUID ownerUuid = UUID.fromString(section.getString("owner_uuid"));
        long createdAt = section.getLong("created_at");

        // 💡 リストとして取得するだけで、TradeItem型として自動復元されます
        List<TradeItem> payItems = readItems(section.getList("pay", new ArrayList<>()));
        List<TradeItem> receiveItems = readItems(section.getList("receive", new ArrayList<>()));

        Map<String, Object> extra = new HashMap<>();
        for (String k : new String[]{"name", "category", "enabled", "bulk", "confirm", "limit_per_player", "cooldown_sec", "limit_on", "cooldown_on"}) {
            if (section.contains(k)) extra.put(k, section.get(k));
        }
        return withSettings(new ShopData(id, ownerName, ownerUuid, createdAt, payItems, receiveItems), extra);
    }

    // ===================================================
    // 🌅 TradeItem ⇔ Map 変換ヘルパー
    // ===================================================

    public void save(ConfigurationSection section) {
        // 基本情報はそのまま
        section.set("id", id);
        section.set("owner", ownerName);
        section.set("owner_uuid", ownerUuid.toString());
        section.set("created_at", createdAt);

        // 💡 TradeItemのリストをそのまま保存（Bukkitが自動的にシリアライズします）
        section.set("pay", payItems);
        section.set("receive", receiveItems);
        section.set("enabled", enabled);
        section.set("bulk", bulk);
        section.set("confirm", confirm);
        section.set("name", name);
        section.set("category", category);
        section.set("limit_per_player", limitPerPlayer);
        section.set("cooldown_sec", cooldownSec);
        section.set("limit_on", limitOn);
        section.set("cooldown_on", cooldownOn);
    }

    /**
     * Map から ShopData を復元する（リロード処理用）
     */
    public static ShopData fromMap(Map<String, Object> map) {
        String id = (String) map.get("id");
        String ownerName = (String) map.get("owner");
        UUID ownerUuid = UUID.fromString((String) map.get("owner_uuid"));
        long createdAt = (long) map.get("created_at");

        // リストを取得（ConfigurationSerializable が自動的に TradeItem に復元してくれます）
        List<TradeItem> payItems = (List<TradeItem>) map.get("pay");
        List<TradeItem> receiveItems = (List<TradeItem>) map.get("receive");

        // もし null なら空のリストにする
        if (payItems == null) payItems = new ArrayList<>();
        if (receiveItems == null) receiveItems = new ArrayList<>();

        return withSettings(new ShopData(id, ownerName, ownerUuid, createdAt, payItems, receiveItems), map);
    }

    /** 旧形式（material / amount の一覧）も今の TradeItem に直して読む。読めない要素があれば例外 */
    private static List<TradeItem> readItems(List<?> raw) {
        List<TradeItem> out = new ArrayList<>();
        for (Object o : raw) {
            if (o instanceof TradeItem t && (t.isMoney() || t.getItemStack() != null)) {
                out.add(t);
            } else if (o instanceof Map<?, ?> m && m.get("material") != null) {
                out.add(fromLegacy(m));
            } else {
                throw new IllegalArgumentException("読めない取引アイテムがあるよ: " + o);
            }
        }
        return out;
    }

    private static TradeItem fromLegacy(Map<?, ?> m) {
        org.bukkit.Material material = org.bukkit.Material.matchMaterial(String.valueOf(m.get("material")));
        if (material == null) throw new IllegalArgumentException("知らない素材: " + m.get("material"));
        // 名前・タグの条件は今の判定に無いので、緩い条件で読み込まずに止める
        if (Boolean.TRUE.equals(m.get("checkCustomName")) || Boolean.TRUE.equals(m.get("checkTag"))) {
            throw new IllegalArgumentException("名前/タグ条件つきの古い取引は作り直してね: " + m);
        }
        org.bukkit.inventory.ItemStack item = new org.bukkit.inventory.ItemStack(material);
        if (m.get("requiredEnchants") instanceof Map<?, ?> enchants) {
            var meta = item.getItemMeta();
            for (Map.Entry<?, ?> e : enchants.entrySet()) {
                var key = org.bukkit.NamespacedKey.fromString(String.valueOf(e.getKey()));
                org.bukkit.enchantments.Enchantment enchant =
                        key == null ? null : org.bukkit.Registry.ENCHANTMENT.get(key);
                // 条件が落ちると安い物で取引できてしまうので、分からない場合は読み込まない
                if (enchant == null || !(e.getValue() instanceof Number level)) {
                    throw new IllegalArgumentException("知らないエンチャント: " + e.getKey());
                }
                if (meta instanceof org.bukkit.inventory.meta.EnchantmentStorageMeta book) {
                    book.addStoredEnchant(enchant, level.intValue(), true);
                } else {
                    meta.addEnchant(enchant, level.intValue(), true);
                }
            }
            item.setItemMeta(meta);
        }
        int amount = m.get("amount") instanceof Number n ? n.intValue() : 1;
        return new TradeItem(item, amount);
    }
}
