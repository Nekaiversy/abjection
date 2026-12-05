package io.github.safedecimal.decayingaftermath.medical;

import java.util.Objects;

/** Persistent trauma details. Arrays never alias a saved state or a caller's mutable buffers. */
public record WoundState(float[] burns,float[] internalBleeding,boolean[] openWounds,boolean[] foreignBodies,
        int[] boneHealing,int[] coolingTicks,float lungCollapse,boolean chestDrain,BleedProfile[] suppressedFlows,
        boolean[] coldInjuries,boolean[] amputated,float[] bandageSoak,int[] dislocationHealing) {
    private static final int COUNT=BodyPart.values().length;
    public WoundState(float[] burns,float[] internalBleeding,boolean[] openWounds,boolean[] foreignBodies,
            int[] boneHealing,int[] coolingTicks,float lungCollapse,boolean chestDrain,BleedProfile[] suppressedFlows,
            boolean[] coldInjuries) {
        this(burns,internalBleeding,openWounds,foreignBodies,boneHealing,coolingTicks,lungCollapse,chestDrain,
                suppressedFlows,coldInjuries,new boolean[COUNT],new float[COUNT],new int[COUNT]);
    }
    /** Compatibility constructor for saved model states without dislocation healing timers. */
    public WoundState(float[] burns,float[] internalBleeding,boolean[] openWounds,boolean[] foreignBodies,
            int[] boneHealing,int[] coolingTicks,float lungCollapse,boolean chestDrain,BleedProfile[] suppressedFlows,
            boolean[] coldInjuries,boolean[] amputated,float[] bandageSoak) {
        this(burns,internalBleeding,openWounds,foreignBodies,boneHealing,coolingTicks,lungCollapse,chestDrain,
                suppressedFlows,coldInjuries,amputated,bandageSoak,new int[COUNT]);
    }
    public WoundState {
        burns=floats(burns); internalBleeding=floats(internalBleeding);
        openWounds=flags(openWounds); foreignBodies=flags(foreignBodies);
        boneHealing=timers(boneHealing); coolingTicks=timers(coolingTicks);
        suppressedFlows=suppressedFlows.clone();
        if(suppressedFlows.length!=COUNT)throw new IllegalArgumentException("Six bleed profiles required");
        for(var flow:suppressedFlows)Objects.requireNonNull(flow);
        coldInjuries=flags(coldInjuries);
        amputated=flags(amputated);
        bandageSoak=floats(bandageSoak);
        dislocationHealing=timers(dislocationHealing);
        if (!Float.isFinite(lungCollapse)) throw new IllegalArgumentException("Invalid lung collapse");
        lungCollapse=Math.clamp(lungCollapse,0,1);
    }
    public static WoundState legacy(BodySnapshot body) {
        float[] burns=new float[COUNT],bleeds=new float[COUNT],soak=new float[COUNT];
        boolean[] open=new boolean[COUNT],foreign=new boolean[COUNT],amp=new boolean[COUNT];
        int[] bones=new int[COUNT],dislocation=new int[COUNT];var suppressed=new BleedProfile[COUNT];boolean[] cold=new boolean[COUNT];
        for(BodyPart part:BodyPart.values()) {
            var p=body.part(part); int i=part.ordinal(); burns[i]=p.burn(); bleeds[i]=p.internalBleeding();
            open[i]=p.openWound(); foreign[i]=p.foreignBody();
            bones[i] = p.fractured() ? Math.round(p.boneRecovery() * BodyModel.BONE_HEAL_TARGET) : 0;
            dislocation[i] = p.dislocated()
                    ? Math.round((1f-p.dislocationRecovery()) * BodyModel.DISLOCATION_HEAL_TARGET) : 0;
            suppressed[i]=p.tourniquet()?BleedProfile.legacy((1-p.integrity())*.18f):BleedProfile.NONE;
            cold[i]=p.coldInjury(); amp[i]=p.amputated(); soak[i]=p.bandageSoak();
        }
        return new WoundState(burns,bleeds,open,foreign,bones,new int[COUNT],1-body.survival().lungFunction(),
                false,suppressed,cold,amp,soak,dislocation);
    }
    @Override public float[] burns(){return burns.clone();}
    @Override public float[] internalBleeding(){return internalBleeding.clone();}
    @Override public boolean[] openWounds(){return openWounds.clone();}
    @Override public boolean[] foreignBodies(){return foreignBodies.clone();}
    @Override public int[] boneHealing(){return boneHealing.clone();}
    @Override public int[] coolingTicks(){return coolingTicks.clone();}
    @Override public BleedProfile[] suppressedFlows(){return suppressedFlows.clone();}
    @Override public boolean[] coldInjuries(){return coldInjuries.clone();}
    @Override public boolean[] amputated(){return amputated.clone();}
    @Override public float[] bandageSoak(){return bandageSoak.clone();}
    @Override public int[] dislocationHealing(){return dislocationHealing.clone();}
    private static float[] floats(float[] a) {
        Objects.requireNonNull(a); if(a.length!=COUNT)throw new IllegalArgumentException("Six wound values required");
        float[] c=a.clone(); for(int i=0;i<c.length;i++){if(!Float.isFinite(c[i]))throw new IllegalArgumentException("Invalid wound");c[i]=Math.clamp(c[i],0,1);} return c;
    }
    private static boolean[] flags(boolean[] a){Objects.requireNonNull(a);if(a.length!=COUNT)throw new IllegalArgumentException("Six wound flags required");return a.clone();}
    private static int[] timers(int[] a){Objects.requireNonNull(a);if(a.length!=COUNT)throw new IllegalArgumentException("Six wound timers required");int[] c=a.clone();for(int i=0;i<c.length;i++)c[i]=Math.clamp(c[i],0,1_000_000);return c;}
}
