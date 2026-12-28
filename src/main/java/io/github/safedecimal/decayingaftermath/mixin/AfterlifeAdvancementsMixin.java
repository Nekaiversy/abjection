package io.github.safedecimal.decayingaftermath.mixin;

import io.github.safedecimal.decayingaftermath.server.ServerAftermathSystem;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerAdvancements.class)
abstract class AfterlifeAdvancementsMixin {
    @Shadow private ServerPlayer player;

    @Inject(method="award",at=@At("HEAD"),cancellable=true)
    private void abjection$noProgressWhileDead(CallbackInfoReturnable<Boolean> result) {
        if(player!=null && ServerAftermathSystem.active(player)) result.setReturnValue(false);
    }
}
