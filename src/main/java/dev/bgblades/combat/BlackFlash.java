package dev.bgblades.combat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * 0.216 (the user's wish): now and then the X of Gojo (GojoPullSystem) ends in black lightning instead of the blue blast: to be seen and heard,
 * no more harm than ever. How likely it is, for each player: 5 % at first, 5 more after every X that ended in the blue blast, 20 at the most.
 * After the lightning, however likely it was, it is 20 for the next one: lightning again, and it stays 20; if not, it is back at 5. When the target
 * has less life left than the move takes, it is 35 for that one alone: no lightning, and all is as it was before it. An X that got nobody does not count.
 */
public final class BlackFlash {
    public static final int STEP = 5, MOST = 20, DEADLY = 35;
    private static final String KEY = "bgbladesBlackFlash", AFTER = "bgbladesBlackFlashAfter";
    /** For the test run: always (true), never (false); null = by chance. */
    public static Boolean forced;
    /** For the test run: how likely the last one was. */
    public static int last;

    private BlackFlash() {}

    /** Will this one end in lightning? deadly = the target will not live through the move. */
    static boolean roll(LivingEntity e, boolean deadly) {
        if (!(e instanceof Player p)) return forced != null && forced;
        last = deadly ? DEADLY : chance(p);
        return forced != null ? forced : comes(e.getRandom(), last);
    }

    private static boolean comes(RandomSource r, int chance) {
        return r.nextInt(100) < chance;
    }

    /** In %, for his next one. */
    public static int chance(Player p) {
        int c = kept(p).getInt(KEY);
        return c == 0 ? STEP : c;
    }

    /** It has ended, so or so. */
    static void settle(LivingEntity e, boolean deadly, boolean black) {
        if (!(e instanceof Player p) || deadly && !black) return;
        CompoundTag tag = kept(p);
        int next = next(chance(p), tag.getBoolean(AFTER), black);
        tag.putInt(KEY, next);
        tag.putBoolean(AFTER, black);
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, tag);
    }

    /** after = the one before this one ended in lightning. */
    private static int next(int chance, boolean after, boolean black) {
        return black ? MOST : after ? STEP : Math.min(MOST, chance + STEP);
    }

    /** (kept with the player in the world, his death included) */
    private static CompoundTag kept(Player p) {
        return p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
    }

    /** For the test run: many of them in a row: how often it came at each chance, and what the chance was in the first ones (* = it came). */
    public static String tried(int times) {
        RandomSource r = RandomSource.create(216);
        int[] all = new int[DEADLY + 1], came = new int[DEADLY + 1];
        int chance = STEP;
        boolean after = false;
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < times; i++) {
            boolean deadly = i % 7 == 6;
            int now = deadly ? DEADLY : chance;
            boolean black = comes(r, now);
            all[now]++;
            if (black) came[now]++;
            if (i < 60) out.append(now).append(black ? "* " : " ");
            if (deadly && !black) continue;
            chance = next(chance, after, black);
            after = black;
        }
        for (int c = STEP; c <= DEADLY; c += STEP) if (all[c] > 0) out.append(String.format(java.util.Locale.ROOT, "| at %d%%: %d of %d = %.2f%% ", c, came[c], all[c], 100.0 * came[c] / Math.max(1, all[c])));
        return out.toString();
    }
}
