package dev.bgblades.client.fx;

import dev.bgblades.BGBlades;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Map;

/**
 * The films of Akaza's ultimate with a sound of their own, given by the user: the Supernova (0.123: sounds/sr_nova.ogg, 11.36 s, ticks 2-229)
 * and the second half of the two fists (0.124: sounds/sr_ruin.ogg, 5.23 s, ticks 66-171).
 * It is the only sound of the film: those of the effects and of the blows on the target are left out while it plays. It is in stereo, which
 * the game does not fade with the distance: that is done here. Full for the two of the film; it stops if the move is broken off.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class SrFilmSound {
    /** Up to NEAR blocks away it is full, from FAR on it is not heard; ticks it takes to die away when the move is broken off. */
    private static final double NEAR = 10, FAR = 48;
    private static final int FADE = 6;
    private static final Map<Integer, Track> PLAYING = new HashMap<>(), ALONE = new HashMap<>();
    /** The effects of such a film are being made right now: their sounds are left out. */
    static boolean mute;

    private SrFilmSound() {}

    private static final class Track extends AbstractTickableSoundInstance {
        final int owner;
        int target;
        int fading;

        Track(SoundEvent sound, int owner, int target) {
            super(sound, SoundSource.PLAYERS, RandomSource.create());
            this.owner = owner;
            this.target = target;
            relative = true;
            attenuation = Attenuation.NONE;
            volume = heard();
        }

        /** How loud it is for this player, from where he stands. */
        private float heard() {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.level == null) return 0;
            if (mc.player.getId() == owner || mc.player.getId() == target) return 1;
            Entity a = mc.level.getEntity(owner);
            return a == null ? 0 : (float) Mth.clamp((FAR - mc.player.distanceTo(a)) / (FAR - NEAR), 0, 1);
        }

        @Override
        public boolean canStartSilent() {
            return true; // (he may come nearer)
        }

        @Override
        public void tick() {
            if (Minecraft.getInstance().level == null || fading > 0 && ++fading > FADE) {
                stop();
                return;
            }
            volume = heard() * (1 - fading / (float) FADE);
        }
    }

    static void start(SoundEvent sound, int owner, int target) {
        end(owner);
        Track track = new Track(sound, owner, target);
        PLAYING.put(owner, track);
        Minecraft.getInstance().getSoundManager().play(track);
    }

    /** 0.244: the second takes over from the first, at a place where both are the same. */
    static void swap(SoundEvent sound, int owner, int target) {
        Track old = PLAYING.get(owner);
        start(sound, owner, target);
        if (old != null) old.fading = FADE - 1;
    }

    /** 0.244: the move is over, the last of the sound is still heard, but it silences nothing any more. */
    static void leave(int owner) {
        PLAYING.remove(owner);
    }

    /** 0.243: only now it is known whom it is about. */
    static void with(int owner, int target) {
        Track track = PLAYING.get(owner);
        if (track != null) track.target = target;
    }

    /** 0.216: one of the user's sounds in the same way, but nothing else is silenced for it and it is always heard to its end. */
    static void alone(SoundEvent sound, int owner, int target) {
        Track track = new Track(sound, owner, target);
        ALONE.put(owner, track);
        Minecraft.getInstance().getSoundManager().play(track);
    }

    /** The move is over: what is left of the sound dies away. */
    static void end(int owner) {
        Track track = PLAYING.remove(owner);
        if (track != null && track.fading == 0) track.fading = 1;
    }

    /** For the tests: is it being played? */
    public static String state() {
        StringBuilder out = new StringBuilder();
        ALONE.forEach((id, track) -> out.append(id).append(" alone ").append(track.getLocation().getPath()).append(Minecraft.getInstance().getSoundManager().isActive(track) ? " on " : " OFF ").append(track.getVolume()).append(' '));
        PLAYING.forEach((id, track) -> out.append(id).append(' ').append(track.getLocation().getPath()).append(Minecraft.getInstance().getSoundManager().isActive(track) ? " on " : " OFF ").append(track.getVolume()));
        return out.toString();
    }

    /** The cries and the blows come from the server, beside one of the two. */
    @SubscribeEvent
    public static void onSound(PlaySoundEvent event) {
        SoundInstance s = event.getSound();
        if (s == null || s instanceof Track || PLAYING.isEmpty()) return;
        if (mute) { // (whatever its kind: the ground that breaks is among the blocks)
            event.setSound(null);
            return;
        }
        SoundSource from = s.getSource();
        if (from != SoundSource.PLAYERS && from != SoundSource.HOSTILE && from != SoundSource.NEUTRAL) return;
        if (PLAYING.values().stream().anyMatch(t -> beside(t.owner, s) || beside(t.target, s))) event.setSound(null);
    }

    private static boolean beside(int id, SoundInstance s) {
        Minecraft mc = Minecraft.getInstance();
        Entity e = mc.level == null ? null : mc.level.getEntity(id);
        return e != null && e.distanceToSqr(s.getX(), s.getY(), s.getZ()) < 9;
    }
}
