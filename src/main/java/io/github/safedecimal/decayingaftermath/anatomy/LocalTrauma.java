package io.github.safedecimal.decayingaftermath.anatomy;

import java.util.ArrayList;

/** Short-lived structural damage around a cut, measured in mitigated game damage. */
final class LocalTrauma {
    enum Mechanism { AXE, EDGE, CRUSH, BLAST, PROJECTILE }
    private record Site(String chain, double at, double damage, long time) {}
    private final ArrayList<Site> sites=new ArrayList<>();
    private static final int MEMORY=400;

    static double load(Mechanism type,float damage,double incidence,double section,boolean joint) {
        if (!Float.isFinite(damage) || damage<=0 || !Double.isFinite(incidence) || !Double.isFinite(section)) return 0;
        double force=switch (type) {
            case AXE -> 1.25*Math.max(0,damage-1);
            case EDGE -> Math.max(0,damage-1.25);
            case CRUSH -> .62*Math.max(0,damage-7);
            case BLAST -> 1.06*Math.max(0,damage-3);
            case PROJECTILE -> .40*Math.max(0,damage-4);
        };
        double normal=Math.clamp(incidence,0,1);
        // A shallow graze does little structural damage. Thick limbs need a larger impulse.
        return force*(.12+.88*normal*normal)*(joint?1.24:1)/Math.clamp(section,.56,2.6);
    }

    /** Game balance, based on the gun pack's per-projectile damage after protection and falloff.
     * A pellet contributes only its own share. Unknown packs keep scaling with their damage. */
    static double gunLoad(String gun,String ammo,float damage,double incidence,double section,boolean joint,double site) {
        if (!Float.isFinite(damage) || damage<=0 || !Double.isFinite(site)) return 0;
        double factor=switch(ammo) {
            case "50bmg", "338" -> 1.12;
            case "12g" -> .82;
            case "30_06", "762x54", "792x57", "45_70", "500mag" -> .88;
            case "308", "50ae", "357mag" -> .68;
            case "9mm", "22wmr", "45acp", "46x30", "57x28" -> .30;
            default -> .55;
        };
        if (gun.equals("minigun") || gun.equals("aa12")) factor*=.85;
        double distal=site>=.80?1.30:site>=.45?1:.87;
        double normal=Math.clamp(incidence,0,1);
        return Math.max(0,damage-1)*factor*distal*(joint?1.22:1)
                *(.10+.90*normal*normal)/Math.clamp(section,.56,2.6);
    }

    boolean strike(String chain,double at,double load,long tick) {
        if (!Double.isFinite(load) || load<=0 || !Double.isFinite(at)) return false;
        sites.removeIf(s->tick<s.time || tick-s.time>MEMORY);
        double total=load;
        int best=-1;
        double distance=.19;
        for (int i=0;i<sites.size();i++) {
            Site previous=sites.get(i);
            double d=Math.abs(at-previous.at);
            if (previous.chain.equals(chain) && d<distance) {
                distance=d;
                best=i;
            }
        }
        if (best>=0) {
            Site old=sites.remove(best);
            double contribution=old.damage*(1-(tick-old.time)/(double)MEMORY)*(1-distance/.24);
            total+=contribution;
            at=(old.at*contribution+at*load)/total;
        }
        if (total>=13.5) {
            sites.removeIf(s->s.chain.equals(chain));
            return true;
        }
        if (sites.size()>=24) sites.removeFirst();
        sites.add(new Site(chain,at,total,tick));
        return false;
    }
}
