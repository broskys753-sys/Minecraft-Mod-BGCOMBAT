package dev.bgblades.client;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import yesman.epicfight.api.animation.Joint;
import yesman.epicfight.api.animation.Pose;
import yesman.epicfight.api.model.Armature;
import yesman.epicfight.api.utils.math.OpenMatrix4f;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.LivingEntityPatch;

/** Where a joint of an entity is in the world right now, read from Epic Fight's current pose (for effects). */
public final class ClientFxJoints {
    private ClientFxJoints() {}

    public static Vec3 joint(LivingEntity e, String name) {
        return point(e, name, Vec3.ZERO);
    }

    /** A point given in a joint's own frame (e.g. down the lower leg to the foot), in the world now. */
    public static Vec3 point(LivingEntity e, String name, Vec3 local) {
        return point(e, name, local, 1f);
    }

    /** The same, between the last tick and this one ('partial'): smooth from frame to frame. */
    public static Vec3 point(LivingEntity e, String name, Vec3 local, float partial) {
        try {
            LivingEntityPatch<?> patch = EpicFightCapabilities.getEntityPatch(e, LivingEntityPatch.class);
            if (patch == null || patch.getAnimator() == null) return null;
            Armature armature = patch.getArmature();
            Joint joint = armature.searchJointByName(name);
            Pose pose = patch.getAnimator().getPose(1f); // getPose(partial) is not the drawn pose: the current one (it moves once a tick)
            if (joint == null || pose == null) return null;
            OpenMatrix4f jt = armature.getBoundTransformFor(pose, joint);
            Vec3 m = OpenMatrix4f.transform(patch.getModelMatrix(partial), OpenMatrix4f.transform(jt, local));
            // Epic Fight's renderer turns the model 180 degrees round Y before the model matrix
            Vec3 off = new Vec3(-m.x, m.y, -m.z);
            Vec3 base = partial >= 1f ? e.position() : new Vec3(Mth.lerp(partial, e.xo, e.getX()), Mth.lerp(partial, e.yo, e.getY()), Mth.lerp(partial, e.zo, e.getZ()));
            return off.lengthSqr() > 9.0 ? null : base.add(off);
        } catch (Throwable t) {
            return null;
        }
    }
}
