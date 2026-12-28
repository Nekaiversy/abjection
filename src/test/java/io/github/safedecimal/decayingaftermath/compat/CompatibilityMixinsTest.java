package io.github.safedecimal.decayingaftermath.compat;
import static org.junit.jupiter.api.Assertions.*;
import java.io.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.*;
class CompatibilityMixinsTest {
 @Test void lastStandUsesThe26_4MobAndDamageHooks() throws Exception {
  var mob = net.minecraft.world.entity.Mob.class;
  var living = net.minecraft.world.entity.LivingEntity.class;
  var level = net.minecraft.server.level.ServerLevel.class;
  var conditions = net.minecraft.world.entity.ai.targeting.TargetingConditions.class;
  assertEquals(living, mob.getDeclaredMethod("asValidTarget", living).getReturnType());
  assertEquals(boolean.class, conditions.getDeclaredMethod("test", level, living, living).getReturnType());
  assertEquals(boolean.class, net.minecraft.world.entity.player.Player.class.getDeclaredMethod("isInvulnerableTo",
          level, net.minecraft.world.damagesource.DamageSource.class).getReturnType());
  assertEquals(void.class, living.getDeclaredMethod("push",net.minecraft.world.entity.Entity.class).getReturnType());
  assertEquals(boolean.class, living.getDeclaredMethod("hasLineOfSight",net.minecraft.world.entity.Entity.class,
          net.minecraft.world.level.ClipContext.Block.class,net.minecraft.world.level.ClipContext.Fluid.class,
          double.class).getReturnType());
  var manifest = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/resources/decaying-aftermath.mixins.json"));
  for (String name : List.of("LastStandTargetMixin","LastStandTargetMixin$Perception")) {
   assertTrue(manifest.contains("\""+name+"\""));
   var injections = annotations("io.github.safedecimal.decayingaftermath.mixin."+name)
           .get("Lorg/spongepowered/asm/mixin/injection/Inject;");
   assertEquals(List.of(name.endsWith("$Perception") ? "test" : "asValidTarget"),injections.getFirst().get("method"));
   assertEquals(true, injections.getFirst().get("cancellable"));
  }
 }
 private static Map<String,List<Map<String,Object>>> annotations(String name)throws IOException{
  Map<String,List<Map<String,Object>>> result=new HashMap<>();
  try(InputStream in=CompatibilityMixinsTest.class.getResourceAsStream("/"+name.replace('.','/')+".class")){
   assertNotNull(in);new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9){
    @Override public MethodVisitor visitMethod(int access,String name,String descriptor,String signature,String[] exceptions){return new MethodVisitor(Opcodes.ASM9){
     @Override public AnnotationVisitor visitAnnotation(String descriptor,boolean visible){Map<String,Object> fields=new HashMap<>();result.computeIfAbsent(descriptor,k->new ArrayList<>()).add(fields);return collector(fields);}
    };}
   },ClassReader.SKIP_CODE|ClassReader.SKIP_DEBUG|ClassReader.SKIP_FRAMES);
  }return result;
 }
 private static AnnotationVisitor collector(Map<String,Object> fields){return new AnnotationVisitor(Opcodes.ASM9){
  @Override public void visit(String name,Object value){fields.put(name,value);}
  @Override public AnnotationVisitor visitArray(String name){List<Object> items=new ArrayList<>();fields.put(name,items);return new AnnotationVisitor(Opcodes.ASM9){@Override public void visit(String name,Object value){items.add(value);}@Override public AnnotationVisitor visitAnnotation(String name,String desc){Map<String,Object> item=new HashMap<>();items.add(item);return collector(item);}};}
  @Override public AnnotationVisitor visitAnnotation(String name,String descriptor){Map<String,Object> nested=new HashMap<>();fields.put(name,nested);return collector(nested);}
 };}
 @Test void primaryDamageHookWrapsOriginalInsteadOfCompetingNativeRedirect()throws Exception{
  var a=annotations("io.github.safedecimal.decayingaftermath.mixin.PlayerBodyMixin");assertFalse(a.containsKey("Lorg/spongepowered/asm/mixin/injection/Redirect;"));
  var w=a.get("Lcom/llamalad7/mixinextras/injector/wrapmethod/WrapMethod;");assertNotNull(w);assertEquals(List.of("actuallyHurt"),w.getFirst().get("method"));
 }
 @Test void bloodaChecksActualBodyDeathNeverMirroredHp()throws Exception{
  var code=java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/io/github/safedecimal/decayingaftermath/blooda/Blooda.java"));
  var medical=code.substring(code.indexOf("void medical("),code.indexOf("void death("));
  assertTrue(medical.contains("snapshot.mode()==BodySnapshot.Mode.DEAD"));
  assertFalse(medical.contains("getHealth("));
  assertTrue(code.contains("!body.dead()) return"));
 }
 @Test void bloodTransfersToAnActualDeadRagdollNeverMirroredHp() throws IOException {
  var calls = new HashSet<String>();
  try (var in = CompatibilityMixinsTest.class.getResourceAsStream(
          "/io/github/safedecimal/decayingaftermath/blooda/Blooda.class")) {
   assertNotNull(in);
   new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
    @Override public MethodVisitor visitMethod(int access,String name,String descriptor,String signature,String[] exceptions) {
     if (!name.equals("death")) return null;
     return new MethodVisitor(Opcodes.ASM9) {
      @Override public void visitMethodInsn(int op,String owner,String name,String desc,boolean itf) {
       calls.add(owner + "." + name);
      }
     };
    }
   },ClassReader.SKIP_DEBUG|ClassReader.SKIP_FRAMES);
  }
  assertTrue(calls.contains("io/github/safedecimal/decayingaftermath/ragdola/RagBody.dead"));
  assertTrue(calls.contains("io/github/safedecimal/decayingaftermath/ragdola/RagBody.id"));
  assertFalse(calls.stream().anyMatch(c -> c.endsWith(".getHealth")));
 }
 @Test void optionalSendDescriptorMatchesByteInspectedNativeApi() throws IOException {
  assertDuplicateSuppression("CruorNetworkCompatMixin",
          "send(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/damagesource/DamageSource;FZ)V");
 }
 @Test void onlyDuplicateDripsAreCancelledLeavingStainHealingUntouched() throws IOException {
  assertDuplicateSuppression("CruorBodyBloodCompatMixin",
          "drip(Lnet/minecraft/world/entity/LivingEntity;Lcom/raiiiden/cruor/client/body/BodyBlood$Body;F)V");
 }
 private static void assertDuplicateSuppression(String mixin, String target) throws IOException {
  String name = "io.github.safedecimal.decayingaftermath.compat.mixin." + mixin;
  var hooks = annotations(name);
  assertFalse(hooks.containsKey("Lcom/llamalad7/mixinextras/injector/wrapoperation/WrapOperation;"));
  var injections = hooks.get("Lorg/spongepowered/asm/mixin/injection/Inject;");
  assertNotNull(injections);
  assertEquals(1, injections.size());
  var inject = injections.getFirst();
  assertEquals(List.of(target), inject.get("method"));
  assertEquals(List.of(Map.of("value", "HEAD")), inject.get("at"));
  assertEquals(false, inject.get("remap"));
  assertEquals(true, inject.get("cancellable"));
  assertEquals(0, inject.get("require"));

  var victims = new HashSet<String>();
  var calls = new HashSet<String>();
  try (var in = CompatibilityMixinsTest.class.getResourceAsStream("/" + name.replace('.', '/') + ".class")) {
   assertNotNull(in);
   new ClassReader(in).accept(new ClassVisitor(Opcodes.ASM9) {
    @Override public MethodVisitor visitMethod(int access,String name,String descriptor,String signature,String[] exceptions) {
     if (!descriptor.endsWith("Lorg/spongepowered/asm/mixin/injection/callback/CallbackInfo;)V")) return null;
     return new MethodVisitor(Opcodes.ASM9) {
      @Override public void visitTypeInsn(int op,String type) {
       if (op == Opcodes.INSTANCEOF) victims.add(type);
      }
      @Override public void visitMethodInsn(int op,String owner,String name,String desc,boolean itf) {
       calls.add(owner + "." + name);
      }
     };
    }
   },ClassReader.SKIP_DEBUG|ClassReader.SKIP_FRAMES);
  }
  assertEquals(Set.of("net/minecraft/world/entity/player/Player", "net/minecraft/world/entity/Mob"), victims);
  assertTrue(calls.contains("org/spongepowered/asm/mixin/injection/callback/CallbackInfo.cancel"));
 }
}
