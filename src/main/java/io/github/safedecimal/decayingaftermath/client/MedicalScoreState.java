package io.github.safedecimal.decayingaftermath.client;

import io.github.safedecimal.decayingaftermath.medical.BodySnapshot;
import java.util.HashSet;
import java.util.Set;

/** One foreground score at a time; exhaustion loops while selected, other cues remain one-shots. */
public final class MedicalScoreState {
    public record Action(String cue,boolean start,boolean stop,float volume,boolean loop) {}
    private final Set<String> played=new HashSet<>();
    private String selected;
    private int quietTicks;
    public Action advance(BodySnapshot body,boolean suppressed) {
        return advance(body,suppressed,false);
    }
    public Action advance(BodySnapshot body,boolean suppressed,boolean staminaBreathing) {
        var levels=MedicalSituationSoundState.volumes(body);
        if(levels.silent()) {if(++quietTicks>=40)played.clear();} else quietTicks=0;
        String cue=suppressed?null:levels.dying()>0?"dying_drone":levels.pain()>0?"pain_drone"
                :levels.tired()>0?"tired_drone":!staminaBreathing&&levels.exhausted()>0?"exhausted_drone":null;
        // Older servers retain their original exhaustion loop.
        if (!staminaBreathing && !suppressed && cue == null && "exhausted_drone".equals(selected) && body != null
                && body.mode() == BodySnapshot.Mode.CONSCIOUS && body.energy() < .55f) cue = selected;
        boolean changed=!java.util.Objects.equals(cue,selected);
        boolean loop="exhausted_drone".equals(cue);
        // A resumed loop must start again after pain, critical music or an intro interrupted it.
        boolean start=changed&&cue!=null&&(loop||played.add(cue)),stop=changed&&selected!=null;
        selected=cue;
        float volume="exhausted_drone".equals(cue)||"tired_drone".equals(cue)?.12f:.7f;
        return new Action(cue,start,stop,volume,loop);
    }
    public void reset() {played.clear();selected=null;quietTicks=0;}
}
