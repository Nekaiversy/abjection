package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.medical.*;
import io.github.safedecimal.decayingaftermath.server.*;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Native food mixins, inventory accounting and authoritative overweight movement in a disposable world. */
public final class PhysiologyGameplayClientGameTest implements FabricClientGameTest {
    @Override public void runTest(ClientGameTestContext context) {
        try (var world = context.worldBuilder().create()) {
            world.getServer().runCommand("gamemode survival @a");
            context.waitFor(c -> c.player != null && ClientMedicalState.received());
            world.getServer().runOnServer(server -> {
                var player = server.getPlayerList().getPlayers().getFirst();
                var healthy = new BodyModel();
                ((ServerBodyOwner)(Object)player).decayingAftermath$setBody(healthy);
                player.getInventory().clearContent();
                for (int i=0; i<4; i++) player.getInventory().setItem(i,new ItemStack(Items.COBBLESTONE,64));
                float mass=InventoryMass.carried(player);
                if (Math.abs(mass-192)> .01f) throw new AssertionError("Four stone stacks must weigh192kg: "+mass);
            });
            context.waitFor(c -> Math.abs(ClientMedicalState.snapshot().survival().carriedMassKg()-192)<.1);
            context.runOnClient(c -> {
                var body=ClientMedicalState.snapshot();
                if (SurvivalMovementPolicy.isOverloaded(body) || body.mode()!=BodySnapshot.Mode.CONSCIOUS)
                    throw new AssertionError("Healthy strong player cannot carry192kg");
                if (SurvivalMovementPolicy.canSprint(body)) throw new AssertionError("Heavy burden still allows sprint");
            });
            world.getServer().runOnServer(server -> {
                var player=server.getPlayerList().getPlayers().getFirst();
                player.getInventory().clearContent();
                for(int i=0;i<24;i++)player.getInventory().setItem(i,new ItemStack(Items.IRON_BLOCK,64));
            });
            context.waitFor(c -> ClientMedicalState.snapshot().survival().carriedMassKg()>1000);
            context.waitTicks(6);
            world.getServer().runOnServer(server -> {
                var player=server.getPlayerList().getPlayers().getFirst();
                var body=ServerMedicalSystem.get(player).snapshot();
                if(!SurvivalMovementPolicy.isOverloaded(body) || SurvivalMovementPolicy.jumpPenalty(body,false)!=1)
                    throw new AssertionError("Tonnes did not block movement/jumping");
                if(player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED)>.00001)
                    throw new AssertionError("Overweight movement attribute still permits walking");
                if(player.getInventory().getItem(0).getCount()!=64)throw new AssertionError("Overload deleted cargo");
                player.getInventory().clearContent();
                var base=new BodyModel().snapshot();
                var survival=new SurvivalSnapshot(1,.25f,37,0,0,1,1,0,0,0,0,0,1,0);
                var bodyModel=BodyModel.restore(new BodySnapshot(1,1,1,0,0,72,BodySnapshot.Mode.CONSCIOUS,
                        1,1,1,base.parts(),survival));
                ((ServerBodyOwner)(Object)player).decayingAftermath$setBody(bodyModel);
                player.getFoodData().setFoodLevel(5);
                player.getFoodData().setSaturation(0);
                ItemStack steak=new ItemStack(Items.COOKED_BEEF);
                steak.get(DataComponents.FOOD).onConsume(player.level(),player,steak,steak.get(DataComponents.CONSUMABLE));
                if(Math.abs(bodyModel.survival().nutrition()-.25f)>.000001 || player.getFoodData().getFoodLevel()!=5)
                    throw new AssertionError("Native food bypassed digestion");
                if(bodyModel.snapshot().survival().organs().stomachFullness()<.39f)
                    throw new AssertionError("Native steak did not enter stomach");
            });
            context.waitFor(c -> ClientMedicalState.snapshot().survival().organs().stomachFullness()>.1);
            context.waitTicks(100);
            context.runOnClient(c -> {
                if(ClientMedicalState.snapshot().survival().nutrition()<=.25f)
                    throw new AssertionError("Stomach/intestines failed to absorb native food");
            });
            System.out.println("REAL_PHYSIOLOGY_GAMEPLAY_PASS:192kg_carryable;tonnes_immovable;cargo_preserved;native_delayed_digestion");
        }
    }
}
