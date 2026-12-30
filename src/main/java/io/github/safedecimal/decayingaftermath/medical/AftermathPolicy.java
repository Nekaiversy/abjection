package io.github.safedecimal.decayingaftermath.medical;

import java.util.Locale;

/** Server ticks select the phase. The client only interpolates within the current shot. */
public final class AftermathPolicy {
    public enum Cause { ORDINARY, SEVERE_DEPRESSION }
    public enum Phase {
        INACTIVE, WALK, DEPARTURE, THOUGHT, SPIRIT, BLACKOUT;
        public boolean inAsh() { return this==WALK || this==DEPARTURE; }
        public boolean cinematic() { return this==BLACKOUT || this==DEPARTURE || this==THOUGHT; }
        public boolean free() { return this==WALK || this==SPIRIT; }
        public boolean finalLife() { return this==DEPARTURE || this==THOUGHT || this==SPIRIT; }
    }
    public static final int DEFAULT_SECONDS=360;
    // death_music.ogg contains 1,512,000 samples per channel at 44.1 kHz.
    public static final int DEATH_MILLIS=34_286;
    public static final int SURPRISE_ODDS=20;
    public static final int DEPARTURE_TICKS=172, THOUGHT_TICKS=112;
    public static final int THOUGHT_COUNT=12;
    public record Point(double x,double y,double z) {}
    public record Shot(Point position,Point target,float yaw,float pitch) {}
    public record Memory(int index,double opacity) {}

    private AftermathPolicy() {}

    public static boolean blackoutComplete(long millis,boolean audioFinished) {
        return millis>=DEATH_MILLIS && (audioFinished || millis>=DEATH_MILLIS+5_000);
    }

    public static Cause fromMood(float moodPoints) {
        return Float.isFinite(moodPoints) && Math.round(moodPoints)<=-100 ? Cause.SEVERE_DEPRESSION : Cause.ORDINARY;
    }
    public static int returnGameModeId(int originalMode,boolean hardcore) {
        if(hardcore) return 3;
        return originalMode==3 ? 0 : Math.clamp(originalMode,0,2);
    }
    public static int checkedSeconds(int seconds) {
        if(seconds<1 || seconds>3600) throw new IllegalArgumentException("deathAftermathSeconds must be 1..3600");
        return seconds;
    }
    public static String timerText(double seconds) {
        int remaining=(int)Math.ceil(Double.isFinite(seconds)?Math.clamp(seconds,0,3600):0);
        return String.format(Locale.ROOT,"%02d:%02d",remaining/60,remaining%60);
    }
    public static double smooth(double t) {
        t=Double.isFinite(t)?Math.clamp(t,0,1):0;
        return t*t*(3-2*t);
    }
    public static double rise(double seconds) { return smooth((seconds-.95)/5.6); }

    /** Dolly out from the face, follow the soul up, then turn to see the body recede. */
    public static Shot camera(Point at,double elapsed) {
        double t=Double.isFinite(elapsed)?Math.clamp(elapsed,0,DEPARTURE_TICKS/20.):0;
        double open=smooth(t/2.8), turn=smooth((t-1.4)/6.4), lift=rise(t), away=smooth((t-5.8)/2.7);
        double angle=-.92+turn*1.54;
        double radius=1.7+open*2.5-away*1.6;
        Point position=new Point(at.x+Math.sin(angle)*radius,
                at.y+1.27+1.1*open+2.4*lift+4.8*away,at.z-Math.cos(angle)*radius);
        Point target=new Point(at.x,at.y+.36+lift*(2.05-1.8*away),at.z+.3*(1-open));
        double dx=target.x-position.x,dy=target.y-position.y,dz=target.z-position.z;
        return new Shot(position,target,(float)Math.toDegrees(Math.atan2(-dx,dz)),
                (float)-Math.toDegrees(Math.atan2(dy,Math.hypot(dx,dz))));
    }

    /** One legible recollection at a time, with silence between them. */
    public static Memory memory(long token,double elapsed) {
        double seconds=Double.isFinite(elapsed)?Math.max(0,elapsed):0;
        int beat=(int)(seconds/16);
        double t=seconds%16;
        return new Memory(Math.floorMod((int)(token^(token>>>32))+beat*5,THOUGHT_COUNT),
                .88*smooth((t-1.8)/1.4)*smooth((9.6-t)/1.8));
    }
}
