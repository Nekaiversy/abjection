package io.github.safedecimal.decayingaftermath.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.safedecimal.decayingaftermath.medical.*;
import io.github.safedecimal.decayingaftermath.network.MedicalNetwork;
import io.github.safedecimal.decayingaftermath.network.MedicalActionPayload;
import io.github.safedecimal.decayingaftermath.coop.CoopPermission;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** CU inertial hand/continuous wrap; fit-thread-tension and tilt-pour are explicit adaptations. */
public final class MedicalProcedureScreen extends Screen {
    private final Screen previous;
    private FieldProcedureView fieldView;
    private boolean alreadyWrapped;
    private final int slot;
    private final BodyPart part;
    private final TreatmentKind kind;
    private final CuHandMotion hand=new CuHandMotion();
    private final ProcedureCursor cursor=new ProcedureCursor();
    private final BandageWrapMotion wrap=new BandageWrapMotion();
    private final FastenerMotion fasteners=new FastenerMotion();
    private ProcedureBudget budget;
    private boolean started,ended,completed,holding,injecting,sourceExhausted;
    private int elapsed,stage,errorTicks,nextSpray,sprayFrames;
    private float scale=1,remaining=1,initialFill=1,lastFill=1,pendingUse,outstanding;
    private int amputationKeep;
    private int ox,oy;
    private double pointerX=128,pointerY=225,offsetX,offsetY,objectX=47,objectY=90;
    private double previousObjectX=47,previousObjectY=90,gripLocalX,gripLocalY;
    private double angle,previousAngle,deviceAngle=-18,potionTilt,syringeAngle;
    private final HandAxisRotation handRotation=HandAxisRotation.shared();
    private boolean syringeInserted;
    private double syringeLockX;
    private float delivered;
    private float toolWork;
    private float amputationProgress;
    private static final int CUT_CENTER_X = 128;
    private double sawDistance,bladeAngle=-45;
    private final ProcedureMotion saw=new ProcedureMotion();
    private int cutLine() {
        return switch(amputationKeep){case 1 -> 138;case 2 -> 171;default -> 96;};
    }
    private MedicalLoopSound syringeLoop;
    private static final int SYRINGE_HEIGHT=123;
    private static final double SYRINGE_ENTRY_Y=128+219*.25,SYRINGE_END_Y=128+345*.25;

    public MedicalProcedureScreen(MedicalInventoryScreen previous,int slot,BodyPart part,TreatmentKind kind) {
        this((Screen)previous,slot,part,kind);
    }
    public MedicalProcedureScreen(CoopPatientScreen previous,int slot,BodyPart part,TreatmentKind kind) {
        this((Screen)previous,slot,part,kind);
    }
    private MedicalProcedureScreen(Screen previous,int slot,BodyPart part,TreatmentKind kind) {
        super(Component.translatable("abjection.procedure.title"));
        this.previous=previous;this.slot=slot;this.part=part;this.kind=kind;
        budget=new ProcedureBudget(0,MedicalSupplyPolicy.ticksPerFill(kind));
        if(kind.injection()) {objectX=116;objectY=128+168*.25-SYRINGE_HEIGHT;}
        if(isWrap()) {
            objectX=pointerX=128;objectY=pointerY=31;
            alreadyWrapped=patientSnapshot().part(part).bandaged();
        }
        previousObjectX=objectX;previousObjectY=objectY;
    }
    @Override protected void init() {
        handRotation.cancel();
        scale=Math.max(.25f,Math.min(1f,Math.min((width-32f)/280,(height-64f)/286)));
        ox=(int)((width-256*scale)/2);oy=(int)((height-256*scale)/2);
        if(!started&&New3dSystem.enabled()&&!isWrap()){
            pointerX=isAmputation()?74:128;pointerY=isAmputation()?94:192;
        }
        if(previous instanceof FieldInventoryScreen field) {
            fieldView=new FieldProcedureView(field.layout());
            scale=fieldView.scale();ox=fieldView.left();oy=fieldView.top();
        } else if(New3dSystem.enabled()) {
            int header=12+font.split(Component.literal(guide()),Math.min(width-24,360)).size()*10;
            scale=Math.max(.25f,Math.min((width-16f)/268,(height-header-20f)/256));
            ox=Math.round((width-256*scale)/2);oy=header;
        }
        if(!started) {
            started=true;initialFill=remaining=lastFill=MedicalNetwork.remainingFill(source());
            if(minecraft.player!=null&&!minecraft.player.hasInfiniteMaterials()
                    &&!MedicalNetwork.canSeparateSupply(minecraft.player.inventoryMenu,slot,source())) {
                ThoughtTyper.enqueue(Component.translatable("abjection.thought.supply_space").getString());onClose();return;
            }
            sendAction(MedicalActionPayload.BEGIN,0);
        }
    }
    public boolean isCareProcedure(){return previous instanceof CoopPatientScreen;}
    private BodySnapshot patientSnapshot(){return isCareProcedure()?CoopPatientScreen.snapshot():ClientMedicalState.snapshot();}
    private net.minecraft.world.entity.player.PlayerSkin patientSkin() {
        return isCareProcedure()?CoopPatientScreen.patientSkin():minecraft.player==null?null:minecraft.player.getSkin();
    }
    private void sendTreatment(float amount){sendAction(MedicalActionPayload.APPLY,amount);}
    private void sendAction(int action,float amount) {
        if(isCareProcedure())CoopPatientScreen.action(action,slot,part,kind,amount);
        else switch(action) {
            case MedicalActionPayload.BEGIN -> ClientMedicalState.beginProcedure(slot,part,kind);
            case MedicalActionPayload.APPLY -> ClientMedicalState.sendTreatment(slot,part,kind,amount);
            case MedicalActionPayload.FINISH -> ClientMedicalState.finishProcedure(slot,part,kind,isAmputation()?amputationKeep:0);
            case MedicalActionPayload.END -> ClientMedicalState.endProcedure();
        }
    }
    private ItemStack source() {return minecraft.player==null?ItemStack.EMPTY:minecraft.player.inventoryMenu.getSlot(slot).getItem();}
    // A slot sync can arrive after tick() but before both the hotbar and notes are drawn.
    private float displayFill() {
        if(isAmputation()||kind.reusable())return remaining;
        var stack=source();
        return stack.isEmpty()||MedicalItems.treatment(stack)!=kind?0:MedicalNetwork.remainingFill(stack);
    }
    private boolean isWrap() {return MedicalSupplyPolicy.wrap(kind);}
    private boolean isAmputation() {return kind==TreatmentKind.AMPUTATION;}
    private int amputationCutY() {
        if(!isAmputation()||amputationKeep==0)return 104;
        var b=CuProcedureGeometry.part(part,111,80,34,116);
        return b.y()+Math.round(b.height()*(amputationKeep==1?.5f:.83f));
    }
    private int maximumAmputationKeep() {
        return Math.max(0,Math.min(2,patientSnapshot().part(part).limb().retained()-1));
    }
    private boolean isPotion() {return kind==TreatmentKind.HEALING_POTION||kind==TreatmentKind.REGENERATION_POTION||kind==TreatmentKind.POTION||kind==TreatmentKind.ANTISEPTIC;}
    private boolean isAntiseptic() {return kind==TreatmentKind.ANTISEPTIC;}
    private boolean draggingTool() {return isAmputation() || holding&&(isWrap()||kind.injection()||isPotion()||stage==0);}
    private double pivotX() {return isWrap()?0:kind.injection()?11.5:isPotion()||kind.simpleTool()||isAmputation()?16:kind==TreatmentKind.SPLINT?13.5:22.5;}
    private double pivotY() {return isWrap()?0:kind.injection()?SYRINGE_HEIGHT:isPotion()||kind.simpleTool()||isAmputation()?16:24.5;}
    private double toolAngle() {return isWrap()?angle*3:kind.injection()?syringeAngle:isPotion()?potionTilt:kind==TreatmentKind.SPLINT?deviceAngle:0;}
    private void captureGrip(double x,double y) {
        offsetX=objectX-x;offsetY=objectY-y;
        var grip=ProcedureToolPose.localGrip(x,y,objectX,objectY,pivotX(),pivotY(),toolAngle());
        gripLocalX=grip.x();gripLocalY=grip.y();
    }
    private int toolWidth() {return kind.injection()?23:isPotion()||kind.simpleTool()||isAmputation()?32:kind==TreatmentKind.SPLINT?27:45;}
    private int toolHeight() {return kind.injection()?123:isPotion()||kind.simpleTool()||isAmputation()?32:49;}
    private boolean canGrab(double x,double y,double toolX,double toolY,double rollAngle) {
        if(isAmputation())return true;
        if(isWrap())return Math.hypot(x-toolX,y-toolY)<=rollSize()/2.0+4;
        if(kind.injection()||isPotion()||stage==0) {
            var local=ProcedureToolPose.localGrip(x,y,toolX,toolY,pivotX(),pivotY(),toolAngle());
            return Math.abs(local.x()+pivotX()-toolWidth()/2.0)<=toolWidth()/2.0+4
                    && Math.abs(local.y()+pivotY()-toolHeight()/2.0)<=toolHeight()/2.0+4;
        }
        if(kind==TreatmentKind.SPLINT||stage==1)
            return Math.abs(x-strapX())<20&&Math.abs(y-strapY())<16;
        return CuProcedureGeometry.windlassGrip(x,y,rollAngle);
    }
    private int strapX() {return (stage%2)==1?96:148;}
    private int strapY() {return stage<3?112:164;}
    private boolean gripReady() {
        return canGrab(isWrap()?pointerX:hand.x(),isWrap()?pointerY:hand.y(),objectX,objectY,angle);
    }
    private void drawGrip(GuiGraphicsExtractor g,double x,double y,double rollAngle,boolean ready) {
        if(isWrap()) {
            ProcedureVisuals.grip(g,x,y,ready);
        } else if(kind.injection()||isPotion()||stage==0) {
            var p=ProcedureToolPose.grip(x,y,pivotX(),pivotY(),toolWidth()/2.0-pivotX(),
                    (kind.injection()?toolHeight()*.36:toolHeight()/2.0)-pivotY(),toolAngle());
            ProcedureVisuals.grip(g,p.x(),p.y(),ready);
        } else if(kind==TreatmentKind.SPLINT||stage==1) {
            ProcedureVisuals.grip(g,strapX(),strapY(),ready);
        } else {
            double a=Math.toRadians(rollAngle);
            for(int side:new int[]{-1,1})ProcedureVisuals.grip(g,128+side*22*Math.cos(a),128+side*22*Math.sin(a),ready);
        }
    }
    float amputationProgress(){return amputationProgress;}
    double wrapAngle(){return wrap.angle();}
    double screenX(double x){return ox+x*scale;}
    double screenY(double y){return oy+y*scale;}
    private void target(double x,double y) {pointerX=Math.clamp((x-ox)/scale,-3,259);pointerY=Math.clamp((y-oy)/scale,-3,259);}
    private static boolean rotationShiftDown() {
        return InputConstants.isKeyDown(InputConstants.KEY_LSHIFT)||InputConstants.isKeyDown(InputConstants.KEY_RSHIFT);
    }
    @Override public void mouseMoved(double x,double y) {
        if(handRotation.drag(x,y,rotationShiftDown()))return;
        target(x,y);
        if(isWrap()&&holding&&!ended) {
            int turns=wrap.turns();
            double rotation=wrap.dragRoll(pointerX+offsetX,pointerY+offsetY);
            objectX=wrap.rollX();objectY=wrap.rollY();angle=wrap.angle();
            queueUse(MedicalSupplyPolicy.wrapCost(rotation));
            if(wrap.turns()>turns)MedicalClient.sound("procedure_bandage",.65f,1);
        }
    }
    @Override public void tick() {
        elapsed++;if(errorTicks>0)errorTicks--;if(sprayFrames>0)sprayFrames--;
        if(isCareProcedure()&&(!CoopPatientScreen.active()||!CoopPatientScreen.allowed(CoopPermission.forTreatment(kind)))) {
            end();minecraft.gui.setScreen(CoopPatientScreen.active()?previous:null);return;
        }
        if(minecraft.player==null||!minecraft.player.isAlive()) {
            if(fieldView!=null)onClose();else end();
            return;
        }
        var mode=ClientMedicalState.snapshot().mode();
        if(mode==BodySnapshot.Mode.UNCONSCIOUS||mode==BodySnapshot.Mode.DEAD) {onClose();return;}
        syncSupply();
        if(sourceExhausted) {if(MedicalSupplyPolicy.installation(kind)&&completed)finish();else onClose();return;}
        previousObjectX=objectX;previousObjectY=objectY;previousAngle=angle;hand.beginTick();
        // A roll is wound by actual pointer travel, never by hand inertia, tremor or wheel events.
        for(int i=0;i<3&&!isWrap()&&!ended&&!handRotation.active();i++) {
            double previousHandX=hand.x();
            hand.step(pointerX,pointerY,false,ClientMedicalState.snapshot().pain(),
                    ClientMedicalState.snapshot().consciousness(),ClientMedicalState.snapshot().energy());
            if(isAmputation())interactAmputation(previousHandX);
            else if(holding)interact(CuHandMotion.STEP);
        }
        if(ended)return;
        if(isAmputation()) {
            float gain=budget.grant(Math.max(0,elapsed-4),Math.min(.1f,(float)(sawDistance/520)),1-amputationProgress);
            sawDistance=0;
            if(gain>0) {
                amputationProgress=Math.min(1,amputationProgress+gain);
                sendTreatment(gain);
                if(elapsed%7==0)MedicalClient.sound("procedure_bandage",.55f,.55f);
                if(amputationProgress>=1-.0001f)finish();
            }
            return;
        }
        if(completed&&!minecraft.player.hasInfiniteMaterials())queueUse(Math.max(0,remaining-outstanding-pendingUse));
        flushUse();syncSupply();
        if(completed&&minecraft.player.hasInfiniteMaterials()&&elapsed>=50) {finish();return;}
        if(kind.injection()&&injecting&&syringeInserted&&holding&&remaining>0) {
            float depth=(float)Math.clamp((objectY+SYRINGE_HEIGHT-SYRINGE_ENTRY_Y)/(SYRINGE_END_Y-SYRINGE_ENTRY_Y),0,1);
            if(depth>0) {if(syringeLoop==null)syringeLoop=MedicalLoopSound.start("procedure_syringe_loop",0,1);syringeLoop.set(depth*.35f,1.6f-remaining);}else stopSyringeLoop();
        } else stopSyringeLoop();
        if(completed&&sourceExhausted&&elapsed>=50)finish();
    }
    private void syncSupply() {
        ItemStack stack=source();
        if(isAmputation()) {
            if(stack.isEmpty()||!MedicalItems.isAmputationTool(stack)||!part.isLimb()
                    ||patientSnapshot().part(part).amputated()) {
                remaining=0;sourceExhausted=true;return;
            }
            remaining=1f-amputationProgress;outstanding=0;lastFill=remaining;return;
        }
        if(stack.isEmpty()||MedicalItems.treatment(stack)!=kind) {remaining=0;sourceExhausted=true;return;}
        if(kind.reusable()) {
            // This is work budget, NOT a disappearing fraction of the metal tool.
            remaining=Math.max(0,initialFill-budget.delivered());outstanding=0;lastFill=remaining;
            if(remaining<=MedicalSupplyPolicy.EMPTY)sourceExhausted=true;return;
        }
        float live=MedicalNetwork.remainingFill(stack);
        // This percentage follows the server item, not a local completion or guessed dose.
        if(live>lastFill+.001f) {remaining=0;sourceExhausted=true;return;}
        outstanding=minecraft.player.hasInfiniteMaterials()?0:Math.max(0,outstanding-Math.max(0,lastFill-live));lastFill=remaining=live;
        if(live<=MedicalSupplyPolicy.EMPTY)sourceExhausted=true;
    }
    private void queueUse(float amount) {pendingUse+=Math.max(0,Math.min(amount,remaining-outstanding-pendingUse));}
    private void flushUse() {
        if(pendingUse<=0)return;
        float granted=budget.grant(Math.max(0,elapsed-4),pendingUse,Math.max(0,remaining-outstanding));
        if(granted<=0)return;
        pendingUse=Math.max(0,pendingUse-granted);outstanding+=granted;
        sendTreatment(granted);if(kind.injection())delivered+=granted;
        if(minecraft.player.hasInfiniteMaterials()&&!MedicalSupplyPolicy.installation(kind)&&budget.delivered()>=1-MedicalSupplyPolicy.EMPTY)
            budget=new ProcedureBudget(Math.max(0,elapsed-4),MedicalSupplyPolicy.ticksPerFill(kind));
    }
    private void interactAmputation(double previousHandX) {
        if(New3dSystem.enabled()) {
            if(holding)sawDistance+=saw.stroke(part.isArm(),bladeAngle,cutLine(),hand.x(),hand.y());
            else saw.reset();
            return;
        }
        if (!holding || Math.abs(pointerY-amputationCutY())>15 || Math.abs(hand.y()-amputationCutY())>22) return;
        double from=Math.clamp(previousHandX,CUT_CENTER_X-50,CUT_CENTER_X+50);
        double to=Math.clamp(hand.x(),CUT_CENTER_X-50,CUT_CENTER_X+50);
        if (Math.abs(hand.velocityX())>7) sawDistance+=Math.abs(to-from);
    }

    private void interact(double seconds) {
        if(kind.injection()) {
            double desiredX=Math.clamp(hand.x()+offsetX,40,190),desiredY=Math.clamp(hand.y()+offsetY,10,SYRINGE_END_Y-SYRINGE_HEIGHT);
            boolean entering=desiredY+SYRINGE_HEIGHT>SYRINGE_ENTRY_Y;
            if(entering&&!syringeInserted&&Math.abs(desiredX+11.5-128)>6) {desiredY=SYRINGE_ENTRY_Y-SYRINGE_HEIGHT;errorTicks=10;entering=false;}
            if(entering&&!syringeInserted) {syringeLockX=desiredX;MedicalClient.sound("procedure_syringe",.6f,1);}
            syringeAngle=entering?(desiredX-syringeLockX)*.5:syringeAngle*(1-4*seconds);
            if(entering&&Math.abs(desiredX-syringeLockX)>20) {
                MedicalClient.sound("procedure_syringe_fail",.6f,1);ThoughtTyper.enqueue(Component.translatable("abjection.thought.careful").getString());onClose();return;
            }
            if(syringeInserted&&!entering&&delivered>0) {syringeInserted=false;onClose();return;}
            objectX=entering?syringeLockX:desiredX;objectY=desiredY;syringeInserted=entering;
            if(injecting&&entering) {float depth=(float)Math.clamp((objectY+SYRINGE_HEIGHT-SYRINGE_ENTRY_Y)/(SYRINGE_END_Y-SYRINGE_ENTRY_Y),0,1);queueUse((float)(depth*seconds/6));}
        } else if(kind.simpleTool()) {
            objectX=Math.clamp(hand.x()+offsetX,15,210);objectY=Math.clamp(hand.y()+offsetY,15,205);
            var wound=CuProcedureGeometry.part(part,111,80,34,116);
            boolean aligned=objectX+16>=wound.x()-8&&objectX+16<=wound.x()+wound.width()+8
                    &&objectY+16>=wound.y()&&objectY+16<=wound.y()+wound.height();
            if(aligned) {
                float work=(float)(seconds/3);toolWork=Math.min(1,toolWork+work);queueUse(work*initialFill);
                if(toolWork>=1-MedicalSupplyPolicy.EMPTY&&MedicalSupplyPolicy.installation(kind)){completed=true;holding=false;}
            }else errorTicks=8;
        } else if(isPotion()) {
            // Keep the acquired point under the hand when turning the bottle, not just when translating it.
            var grip=ProcedureToolPose.grip(0,0,pivotX(),pivotY(),gripLocalX,gripLocalY,potionTilt);
            objectX=Math.clamp(hand.x()-grip.x(),15,210);objectY=Math.clamp(hand.y()-grip.y(),15,205);
            var mouth=CuProcedureGeometry.bottleMouth(objectX,objectY,potionTilt);
            if(isAntiseptic()) {
                stage=sprayAligned(mouth)?1:0;
            } else {
                float rate=CuProcedureGeometry.pourStrength(potionTilt);
                if(CuProcedureGeometry.overWound(part,mouth)&&rate>0) {stage=1;queueUse((float)(seconds*rate/6));}
                else {stage=0;if(rate>0)errorTicks=8;}
            }
        } else if(stage==0) {
            var grip=ProcedureToolPose.grip(0,0,pivotX(),pivotY(),gripLocalX,gripLocalY,toolAngle());
            objectX=Math.clamp(hand.x()-grip.x(),15,215);objectY=Math.clamp(hand.y()-grip.y(),15,205);
        } else if(kind==TreatmentKind.SPLINT||stage==1) {
            var pull=fasteners.pull(stage,hand.x(),hand.y(),seconds);queueUse(pull.fraction()*initialFill);
            if(pull.offRail())errorTicks=8;
            if(pull.complete()) {
                stage++;holding=false;
                if(kind==TreatmentKind.SPLINT&&stage>=5) {completed=true;MedicalClient.sound("procedure_splint",.6f,1);}
                if(kind==TreatmentKind.TOURNIQUET&&stage==2)wrap.grab(hand.x(),hand.y());
            }
        } else if(kind==TreatmentKind.TOURNIQUET&&stage==2) {
            queueUse((float)(wrap.advance(hand.x(),hand.y())*initialFill*.75/3));angle=wrap.angle();
            if(wrap.turns()>=3) {completed=true;holding=false;}
        }
    }
    private boolean sprayAligned(CuProcedureGeometry.Point nozzle) {
        return New3dSystem.enabled()?ProcedureMotion.aimed(objectX+16,objectY+16,potionTilt)
                :CuProcedureGeometry.contains(CuProcedureGeometry.antisepticZone(part),nozzle);
    }
    @Override public boolean mouseClicked(MouseButtonEvent event,boolean doubleClick) {
        if(ended)return false;
        if(!isWrap()&&handRotation.begin(event.button(),rotationShiftDown(),event.x(),event.y(),hand.x(),hand.y())) {
            hand.holdPosition();
            return true;
        }
        if(handRotation.active()) return true;
        target(event.x(),event.y());
        if(event.button()==3&&isAntiseptic()&&holding) {
            // Check the current bottle pose, not a stage left over from an earlier grab.
            var nozzle=CuProcedureGeometry.bottleMouth(objectX,objectY,potionTilt);
            if(minecraft.player!=null && !sourceExhausted && elapsed>=nextSpray
                    && sprayAligned(nozzle)) {
                boolean creative=minecraft.player.hasInfiniteMaterials();
                float available=creative?1:remaining;
                float cost=MedicalSupplyPolicy.sprayCost(available);
                float granted=budget.grantSpray(Math.max(0,elapsed-4),cost,available);
                if(granted>0) {
                    sendTreatment(granted);
                    nextSpray=elapsed+MedicalSupplyPolicy.SPRAY_COOLDOWN+2;
                    sprayFrames=8;MedicalClient.sound("procedure_spray",.65f,1);
                    if(creative&&budget.delivered()>=1-MedicalSupplyPolicy.EMPTY)
                        budget=new ProcedureBudget(Math.max(0,elapsed-4),MedicalSupplyPolicy.ticksPerFill(kind));
                }
            }
            return true;
        }
        if(event.button()==3&&kind.injection()&&syringeInserted&&holding) {injecting=true;return true;}
        if(event.button()!=1)return false;
        double x=isWrap()?pointerX:hand.x(),y=isWrap()?pointerY:hand.y();
        if(completed||!(holding=canGrab(x,y,objectX,objectY,angle)))return false;
        if(draggingTool())captureGrip(x,y);
        if(isWrap())wrap.grabRoll(objectX,objectY);
        else if(kind==TreatmentKind.TOURNIQUET&&stage==2)wrap.grab(x,y);
        return true;
    }
    @Override public boolean mouseDragged(MouseButtonEvent event,double dx,double dy) {
        mouseMoved(event.x(),event.y());
        return handRotation.active()||holding&&!ended;
    }
    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if(handRotation.release(event.button())) return true;
        if(!handRotation.active()) target(event.x(),event.y());
        if(event.button()==3) {injecting=false;stopSyringeLoop();return true;}
        if(event.button()!=1)return false;
        if(isWrap())wrap.releaseRoll();
        if(holding&&stage==0&&MedicalSupplyPolicy.installation(kind)&&!kind.simpleTool()) {
            if(CuProcedureGeometry.deviceAligned(objectX,objectY,deviceAngle,kind==TreatmentKind.SPLINT)) {objectX=116;objectY=105;stage=1;}
            else errorTicks=12;
        }
        holding=false;injecting=false;stopSyringeLoop();return true;
    }
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical) {
        boolean spatialCut=New3dSystem.enabled()&&isAmputation();
        boolean shift=rotationShiftDown();
        // In the 3D saw procedure Shift+wheel selects the joint. Shift+middle drag still rotates the wrist.
        if(!spatialCut&&handRotation.scroll(vertical,shift)) return true;
        if(isWrap()||handRotation.active()) return true;
        if(New3dSystem.enabled()&&isAntiseptic()&&holding){potionTilt=(potionTilt+vertical*10)%360;return true;}
        if(spatialCut&&!shift){
            bladeAngle=(bladeAngle+vertical*15)%360;saw.reset();return true;
        }
        if(isAmputation()) {if(amputationProgress>0)return true;saw.reset();amputationKeep=Math.clamp(amputationKeep+(vertical>0?1:-1),0,maximumAmputationKeep());return true;}
        target(x,y);
        if(holding&&kind==TreatmentKind.SPLINT&&stage==0) {deviceAngle=Math.clamp(deviceAngle+vertical*3,-45,45);return true;}
        if(holding&&isPotion()&&!isAntiseptic()) {potionTilt=Math.clamp(potionTilt+vertical*8,0,110);return true;}
        return false;
    }
    @Override public void extractRenderState(GuiGraphicsExtractor graphics) {
        int mouseX=graphics.mouseX(), mouseY=graphics.mouseY(); float partialTick=minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        if(!minecraft.isWindowActive()) {
            handRotation.cancel();
            if(isWrap()){holding=false;wrap.releaseRoll();}
            cursor.restore();
        } else if(!ended)cursor.hide(minecraft.getWindow().handle());
        double toolX=ProcedureToolPose.interpolate(previousObjectX,objectX,partialTick),toolY=ProcedureToolPose.interpolate(previousObjectY,objectY,partialTick);
        double handX=hand.visualX(partialTick),handY=hand.visualY(partialTick);
        double visualAngle=previousAngle+(((angle-previousAngle+540)%360)-180)*Math.clamp(partialTick,0,1);
        if(isWrap()) {
            // The sampled roll is also the rendered grip; events must not wait for a physics tick.
            toolX=objectX;toolY=objectY;visualAngle=angle;
            handX=holding?objectX-offsetX:pointerX;
            handY=holding?objectY-offsetY:pointerY;
        } else if(isAmputation()) {
            if(!New3dSystem.enabled()&&holding&&Math.abs(pointerY-amputationCutY())<=15) handY=amputationCutY();
            toolX=handX-16;
            toolY=handY-16;
        } else if(draggingTool()) {
            var grip=ProcedureToolPose.grip(toolX,toolY,pivotX(),pivotY(),gripLocalX,gripLocalY,toolAngle());
            handX=grip.x();handY=grip.y();
        }
        if(New3dSystem.enabled()) {
            extractScene(graphics,toolX,toolY,handX,handY,visualAngle);
            return;
        }
        if(fieldView==null) {
            extractTransparentBackground(graphics);
            MedicalPanelRenderer.extract(graphics,MedicalPanelLayout.forScreen(width,height));
        } else fieldView.clip(graphics);
        graphics.pose().pushMatrix();graphics.pose().translate(ox,oy);graphics.pose().scale(scale,scale);
        if(fieldView==null){
            ProcedureVisuals.frame(graphics);
            graphics.centeredText(font,Component.translatable(part.translationKey()).getString(),128,-1,0xFFDDE3DE);
        }
        if(isWrap()) {
            if(New3dSystem.enabled()) {
                Minigame3dRenderer.draw3dProcedureLimb(graphics, part, (float)handX, (float)handY,patientSkin());
                graphics.nextStratum();
            }
            MedicalClient.blit(graphics,"bandage_inner",65,65,126,126,164,164,0xFFFFFFFF);
            int diameter=Math.round(150*wrap.sizeMultiplier());
            MedicalClient.radialTexture(graphics,"bandage",128-diameter/2,128-diameter/2,diameter,200,wrap.coverage(),0xFFFFFFFF);
            double radians=Math.toRadians(angle);
            graphics.pose().pushMatrix();graphics.pose().translate(128,128);graphics.pose().rotate((float)radians);
            MedicalClient.blit(graphics,"bandage_pointer",-101,-101,202,202,300,300,0xFFFFFFFF);graphics.pose().popMatrix();
            if(!holding)drawBandageRoll(graphics,toolX,toolY,visualAngle);
            var woundPart=patientSnapshot().part(part);
            MedicalStatusIcons.drawBleeding(graphics,woundPart,128,128,32,MedicalStatusIcons.bleedingColor(woundPart));
        } else if(kind.injection()) {
            if(New3dSystem.enabled()) {
                Minigame3dRenderer.draw3dProcedureLimb(graphics, part, (float)handX, (float)handY,patientSkin());
                graphics.nextStratum();
            }
            MedicalClient.blit(graphics,"syringe_ground",-22,(int)Math.round(SYRINGE_ENTRY_Y),300,44,200,29,0xFFFFFFFF);
            CuMedicalHand.line(graphics,122,(int)SYRINGE_ENTRY_Y,134,(int)SYRINGE_ENTRY_Y);
            if(!holding)drawSyringe(graphics,toolX,toolY);
        } else if(isPotion()) {
            drawSelectedPart(graphics,111,80,34,116,handX,handY);
            if(isAntiseptic()) {
                var zone=CuProcedureGeometry.antisepticZone(part);
                graphics.fill(zone.x(),zone.y(),zone.x()+zone.width(),zone.y()+zone.height(),0x242ED5C7);
                graphics.outline(zone.x(),zone.y(),zone.width(),zone.height(),holding&&stage==1?0xFF8EF2BC:0xFFA4CCC6);
                var wound=CuProcedureGeometry.part(part,111,80,34,116);
                // Render the server's protection status even before returning to the inventory.
                var state=patientSnapshot().part(part);
                MedicalStatusIcons.draw(graphics,MedicalStatusIcons.disinfection(state),
                        wound.x()+wound.width()+17,wound.y()+wound.height()/2,23,
                        MedicalStatusIcons.disinfectionColor(state));
            }
        } else if(isAmputation()) {
            ProcedureVisuals.part(graphics,part,111,80,34,116);
            var limbBox = CuProcedureGeometry.part(part, 111, 80, 34, 116);
            graphics.fill(limbBox.x()-12,amputationCutY(),limbBox.x()+limbBox.width()+12,amputationCutY()+1,0xFFAA968D);
            int cutWidth=Math.round(limbBox.width()*amputationProgress);
            if(cutWidth>0)graphics.fill(limbBox.x(),amputationCutY()-1,limbBox.x()+cutWidth,amputationCutY()+2,0xFFE04C4B);
        } else if(kind.simpleTool()) {
            drawSelectedPart(graphics,111,80,34,116,handX,handY);
            if(!holding)drawSimpleTool(graphics,toolX,toolY);
            var wound=CuProcedureGeometry.part(part,111,80,34,116);
            graphics.fill(wound.x()-3,wound.y(),wound.x()-1,wound.y()+wound.height(),0xFFBDD1C0);
        } else {
            drawSelectedPart(graphics,117,75,27,116,handX,handY);
            if(stage==0) {
                int toolWidth=kind==TreatmentKind.SPLINT?27:45;
                if(!holding)drawDevice(graphics,toolX,toolY,toolWidth);
                int cue=errorTicks>0?0xFFF08888:CuProcedureGeometry.deviceAligned(objectX,objectY,deviceAngle,kind==TreatmentKind.SPLINT)?0xFFBDD1C0:0xFF707A73;
                graphics.fill(114,103,116,113,cue);graphics.fill(114,103,124,105,cue);
                graphics.fill(116+toolWidth+1,146,116+toolWidth+3,156,cue);graphics.fill(116+toolWidth-7,154,116+toolWidth+3,156,cue);
            } else {
                MedicalClient.blit(graphics,kind==TreatmentKind.SPLINT?"splint":"tourniquet",116,104,kind==TreatmentKind.SPLINT?27:45,49,kind==TreatmentKind.SPLINT?16:36,kind==TreatmentKind.SPLINT?29:39,0xFFFFFFFF);
                if(kind==TreatmentKind.SPLINT) {ProcedureVisuals.rail(graphics,112,fasteners.progress(1),fasteners.progress(2),stage<=2);ProcedureVisuals.rail(graphics,164,fasteners.progress(3),fasteners.progress(4),stage>2);}
                else {ProcedureVisuals.rail(graphics,112,fasteners.progress(1),0,stage==1);if(stage>=2) {graphics.pose().pushMatrix();graphics.pose().translate(128,128);graphics.pose().rotate((float)Math.toRadians(angle));CuMedicalHand.cube(graphics,-23,-3,46,6,3);CuMedicalHand.cube(graphics,-26,-6,7,12,2);CuMedicalHand.cube(graphics,19,-6,7,12,2);graphics.pose().popMatrix();}}
            }
        }
        ProcedureVisuals.beginWorkArea(graphics);
        var handPose=HandPositionPose.at(handX,handY,256,256,false);
        CuMedicalHand.extract(graphics,handX,handY,handPose,handRotation.angle(),holding||injecting||isAmputation());
        if(New3dSystem.enabled()) graphics.nextStratum();
        // Held items stay readable in front of the translucent arm, at the same frame-time grip.
        if(draggingTool()) {
            if(isWrap())drawBandageRoll(graphics,toolX,toolY,visualAngle);
            else if(kind.injection())drawSyringe(graphics,toolX,toolY);
            else if(kind.simpleTool()||isAmputation())drawSimpleTool(graphics,toolX,toolY);
            else if(!isPotion())drawDevice(graphics,toolX,toolY,kind==TreatmentKind.SPLINT?27:45);
        }
        if(isPotion())drawPotion(graphics,toolX,toolY);
        if(!holding&&!completed)drawGrip(graphics,toolX,toolY,visualAngle,gripReady());
        graphics.disableScissor();
        if(isAmputation()) graphics.centeredText(font,Component.translatable("abjection.procedure.amputation_level."+amputationKeep).getString(),128,230,0xFFFFB6A9);
        Component supplyLabel=isAmputation()?Component.translatable("abjection.procedure.amputation_progress",Math.round(amputationProgress*100))
                :kind.reusable()?Component.translatable("abjection.procedure.reusable")
                :Component.translatable("abjection.procedure.remaining",SupplyOverlayLayout.percentValue(displayFill()));
        if(fieldView!=null){
            graphics.pose().popMatrix();
            graphics.disableScissor();
            fieldNotes(graphics,supplyLabel);
            return;
        }
        graphics.centeredText(font,supplyLabel.getString(),128,244,0xFFE4E9E4);
        float bar=kind.reusable()?(source().getMaxDamage()-source().getDamageValue())/(float)Math.max(1,source().getMaxDamage()):remaining;
        graphics.fill(89,259,167,261,0xFF414A43);graphics.fill(89,259,89+Math.round(78*bar),261,0xFFC3CFC4);
        if(errorTicks>0)graphics.centeredText(font,Component.translatable("abjection.procedure.guide.steady").getString(),128,222,0xFFF08888);
        else if((kind==TreatmentKind.FENTANYL||kind==TreatmentKind.COMBAT_STIMULANT)&&delivered>0.40f)
            graphics.centeredText(font,Component.translatable("abjection.procedure.high_dose_warning",Math.round(delivered*100)).getString(),128,222,0xFFFF9A62);
        graphics.pose().popMatrix();
        var lines=ProcedureVisuals.lines(guide()+" "+Component.translatable("abjection.procedure.rotate_hand").getString(),280,font::width);
        graphics.pose().pushMatrix();graphics.pose().translate(ox,oy);graphics.pose().scale(scale,scale);
        int gy=-lines.size()*11-17;for(String line:lines) {graphics.centeredText(font,line,128,gy,0xFFE4E9E4);gy+=11;}
        graphics.pose().popMatrix();
        graphics.centeredText(font,Component.translatable("abjection.procedure.cancel").getString(),width/2,Math.min(height-12,(int)(oy+272*scale+6)),0xFFB8C0BA);
        // Medical foreground is extracted once at the end of Gui.extractRenderState.
        MedicalPanelRenderer.extractTooltip(graphics,MedicalPanelLayout.forScreen(width,height),mouseX,mouseY);
    }
    private void extractScene(GuiGraphicsExtractor g,double tx,double ty,double hx,double hy,double rotation) {
        if(fieldView==null) {
            extractTransparentBackground(g);
            g.fill(0,0,width,height,0x66111718);
        } else fieldView.clip(g);
        g.pose().pushMatrix();
        g.pose().translate(ox,oy);g.pose().scale(scale,scale);
        var scene=new InventoryScene.Group();
        boolean vertical=isAmputation()&&part.isArm();
        float yaw=isWrap()?22+(float)Math.sin(Math.toRadians(rotation))*9:15;
        double center=kind.injection()?190:isWrap()?128:138;
        var patient=patientSnapshot();
        var injury=patient.part(part);
        float coverage=isWrap()?(alreadyWrapped?1:wrap.coverage()):injury.bandaged()?1:0;
        int flags=coverage>0?io.github.safedecimal.decayingaftermath.compat.MedicalVisualNetwork.flagsFor(patient).get(part.ordinal()):0;
        ProcedureModels.subject(scene,part,patientSkin(),vertical,center,yaw,coverage,flags);
        var atlas=Backpack3dRenderer.ATLAS;
        if(!isAmputation()&&!kind.injection()&&coverage==0&&injury.openWound())
            scene.model(ProcedureModels.WOUND,atlas,128,center,-49,80,0,0,-23);
        if(isWrap()) {
            if(holding||coverage>0)ProcedureModels.gauze(scene,tx,ty,rollSize(),part);
            scene.item(source(),tx,ty,rollSize(),-16,28,(float)rotation*3);
        } else if(isAntiseptic()) {
            scene.item(source(),tx+16,ty+16,42,0,20,(float)potionTilt);
            if(sprayFrames>0)for(int i=0;i<12;i++) {
                double a=Math.toRadians(potionTilt+(i%5-2)*2);
                double distance=22+((8-sprayFrames)*8+i*7)%64;
                scene.model(ProcedureModels.DROPLET,atlas,tx+16+Math.sin(a)*distance,ty+16-Math.cos(a)*distance,-65,32,0,35,20);
            }
        } else if(isAmputation()) {
            double cross=saw.engaged()?cutLine():vertical?hx:hy;
            double along=vertical?hy:hx;
            // Offset the handle toward the hand as the blade sinks into the cut.
            if(saw.engaged())cross+=6*amputationProgress;
            scene.item(source(),vertical?cross:along,vertical?along:cross,70,-8,9,(float)bladeAngle+45);
            if(amputationProgress>0) {
                int marks=Math.round(12*amputationProgress);
                for(int i=0;i<marks;i++)
                    scene.model(ProcedureModels.WOUND,atlas,vertical?cutLine():113+i*2.6,
                            vertical?123+i*2.6:cutLine(),-34,30,0,0,vertical?90:0);
            }
        } else if(kind.injection()) {
            scene.model(ProcedureModels.NEEDLE,atlas,tx+11.5,ty+SYRINGE_HEIGHT,-70,123,0,18,(float)syringeAngle);
        } else if(kind.simpleTool()||isPotion()) {
            scene.item(source(),tx+16,ty+16,34,-8,18,(float)potionTilt);
        } else {
            boolean splint=kind==TreatmentKind.SPLINT;
            if(stage==0)scene.item(source(),tx+pivotX(),ty+24.5,56,-10,18,(float)toolAngle());
            else scene.model(splint?ProcedureModels.SPLINT:ProcedureModels.STRAP,atlas,tx+pivotX(),ty+24.5,-70,
                    splint?68:90,-12,10,(float)toolAngle());
            if(!splint&&stage>=2)scene.model(ProcedureModels.BAR,atlas,128,128,-95,80,0,10,(float)rotation);
        }
        scene.render(g,0,0,256,256);
        g.nextStratum();
        int cue=0xFFEDD198;
        if(isAmputation()) {
            int cut=cutLine();
            int color=saw.engaged()?0xFF92D7B2:cue;
            if(vertical)g.fill(cut-1,104,cut+1,172,color);
            else g.fill(94,cut-1,162,cut+1,color);
            g.centeredText(font,Component.translatable("abjection.procedure.amputation_level."+amputationKeep).getString(),128,224,color);
        } else if(isAntiseptic()) {
            int color=ProcedureMotion.aimed(tx+16,ty+16,potionTilt)?0xFF92D7B2:cue;
            g.outline(119,129,18,18,color);
            double a=Math.toRadians(potionTilt);
            for(int i=23;i<96;i+=5){
                int px=(int)(tx+16+i*Math.sin(a)),py=(int)(ty+16-i*Math.cos(a));
                g.fill(px,py,px+2,py+2,color);
            }
        } else if(kind.injection())g.outline(122,(int)SYRINGE_ENTRY_Y,12,6,syringeInserted?0xFF92D7B2:cue);
        else if(kind==TreatmentKind.SPLINT||kind==TreatmentKind.TOURNIQUET){
            if(stage==0)g.outline(116,105,toolWidth(),49,CuProcedureGeometry.deviceAligned(tx,ty,deviceAngle,kind==TreatmentKind.SPLINT)?0xFF92D7B2:cue);
            else {
                ProcedureVisuals.rail(g,112,fasteners.progress(1),fasteners.progress(2),stage<=2);
                if(kind==TreatmentKind.SPLINT)ProcedureVisuals.rail(g,164,fasteners.progress(3),fasteners.progress(4),stage>2);
            }
        }
        if(!holding&&!isAmputation()&&!completed)drawGrip(g,tx,ty,rotation,gripReady());
        g.pose().pushMatrix();g.pose().translate((float)hx,(float)hy);g.pose().scale(.52f,.52f);
        Minigame3dRenderer.draw3dHandAt(g,0,0,HandPositionPose.at(hx,hy,256,256,false),handRotation.angle(),holding);
        g.pose().popMatrix();
        g.nextStratum();
        Component label=isAmputation()?Component.translatable("abjection.procedure.amputation_progress",Math.round(100*amputationProgress))
                :kind.reusable()?Component.translatable("abjection.procedure.reusable")
                :Component.translatable("abjection.procedure.remaining",SupplyOverlayLayout.percentValue(displayFill()));
        if(fieldView!=null){
            g.pose().popMatrix();
            g.disableScissor();
            fieldNotes(g,label);
            return;
        }
        g.centeredText(font,label.getString(),128,241,0xFFF0ECE1);
        g.fill(74,253,182,255,0xFF454D4A);
        g.fill(74,253,74+Math.round(108*(isAmputation()?amputationProgress:remaining)),255,0xFFA8D9C0);
        if(errorTicks>0)g.centeredText(font,Component.translatable("abjection.procedure.guide.steady").getString(),128,211,0xFFFFA08B);
        if((kind==TreatmentKind.FENTANYL||kind==TreatmentKind.COMBAT_STIMULANT)&&delivered>.4f)
            g.centeredText(font,Component.translatable("abjection.procedure.high_dose_warning",Math.round(delivered*100)).getString(),128,220,0xFFFF9A62);
        g.pose().popMatrix();
        var lines=font.split(Component.literal(guide()),Math.min(width-24,360));
        int y=6;
        for(var line:lines){g.text(font,line,(width-font.width(line))/2,y,0xFFE1EDE7,true);y+=10;}
        g.centeredText(font,Component.translatable("abjection.procedure.cancel").getString(),width/2,height-12,0xFFC5D3CC);
    }

    private void fieldNotes(GuiGraphicsExtractor g,Component status) {
        Component alert=null;
        if(errorTicks>0)alert=Component.translatable("abjection.procedure.guide.steady");
        if((kind==TreatmentKind.FENTANYL||kind==TreatmentKind.COMBAT_STIMULANT)&&delivered>.4f)
            alert=Component.translatable("abjection.procedure.high_dose_warning",Math.round(delivered*100));
        fieldView.notes(g,font,source().getHoverName(),part,Component.literal(guide()),status,
                isAmputation()?amputationProgress:displayFill(),alert,Component.translatable("abjection.procedure.cancel"));
    }
    private int rollSize() {
        double material=1-(1-remaining)*(1-remaining);
        return New3dSystem.enabled()?Math.max(24,(int)(48*material)):Math.max(1,(int)(78*material));
    }
    private void drawBandageRoll(GuiGraphicsExtractor graphics,double x,double y,double visualAngle) {
        int size=rollSize();graphics.pose().pushMatrix();graphics.pose().translate((float)x,(float)y);graphics.pose().rotate((float)Math.toRadians(visualAngle*3));
        if(kind==TreatmentKind.PRESSURE_DRESSING) {
            graphics.pose().scale(size/16f,size/16f);
            graphics.item(source(),-8,-8);
        } else MedicalClient.blit(graphics,"bandage_roll",-size/2,-size/2,size,size,104,104,0xFFFFFFFF);
        graphics.pose().popMatrix();
    }
    private void drawDevice(GuiGraphicsExtractor graphics,double x,double y,int width) {
        graphics.pose().pushMatrix();graphics.pose().translate((float)x+width/2f,(float)y+24.5f);graphics.pose().rotate((float)Math.toRadians(kind==TreatmentKind.SPLINT?deviceAngle:0));
        MedicalClient.blit(graphics,kind==TreatmentKind.SPLINT?"splint":"tourniquet",-width/2,-24,width,49,kind==TreatmentKind.SPLINT?16:36,kind==TreatmentKind.SPLINT?29:39,0xFFFFFFFF);graphics.pose().popMatrix();
    }
    private void drawSyringe(GuiGraphicsExtractor graphics,double x,double y) {
        graphics.pose().pushMatrix();graphics.pose().translate((float)x+11.5f,(float)y+SYRINGE_HEIGHT);graphics.pose().rotate((float)Math.toRadians(syringeAngle));
        MedicalClient.blit(graphics,"syringe",-12,-SYRINGE_HEIGHT,23,123,30,164,0xFFFFFFFF);
        int fillHeight=Math.round(59*remaining);
        if(fillHeight>0) {
            int sourceHeight=Math.max(1,Math.round(78*remaining));
            graphics.blit(GuiPipeline.TEXTURED,Identifier.fromNamespaceAndPath("abjection","textures/gui/procedures/syringe_fill.png"),
                    -9,-40-fillHeight,0f,78-sourceHeight,15,fillHeight,20,sourceHeight,20,78,syringeColor());
        }
        graphics.fill(-15,-SYRINGE_HEIGHT+Math.round((1-remaining)*20)-1,14,-SYRINGE_HEIGHT+Math.round((1-remaining)*20)+1,0xFFEAEAEA);graphics.pose().popMatrix();
    }
    private int syringeColor(){return switch(kind){case ANESTHETIC->0xFF9B58C9;case BLOOD_BAG->0xFFB43A35;
        case SALINE->0xFFB7DAE3;case NALOXONE->0xFFDCB559;case COMBAT_STIMULANT->0xFFE59A45;
        case BOTCHED_INJECTION->0xFF84AF3E;default->0xFF0084AD;};}
    private void drawSimpleTool(GuiGraphicsExtractor graphics,double x,double y) {
        graphics.pose().pushMatrix();graphics.pose().translate((float)x+16,(float)y+16);
        if(isAmputation())graphics.pose().rotate((float)(Math.PI/4));
        graphics.pose().scale(2,2);
        graphics.item(source(),-8,-8);graphics.pose().popMatrix();
    }
    private void drawPotion(GuiGraphicsExtractor graphics,double x,double y) {
        graphics.pose().pushMatrix();graphics.pose().translate((float)x+16,(float)y+16);graphics.pose().rotate((float)Math.toRadians(potionTilt));graphics.pose().scale(2,2);graphics.item(source(),-8,-8);graphics.pose().popMatrix();
        if(holding&&(isAntiseptic()?sprayFrames>0:stage==1)) {
            var mouth=CuProcedureGeometry.bottleMouth(x,y,potionTilt);var wound=CuProcedureGeometry.part(part,111,80,34,116);
            int bottom=isAntiseptic()?Math.max((int)mouth.y()+10,wound.y()+9):wound.y()+wound.height()-4;
            int span=Math.max(1,bottom-(int)mouth.y()-3);
            for(int i=0;i<5;i++) {int dy=(int)mouth.y()+3+(elapsed*3+i*7)%span;int dx=isAntiseptic()?(i-2)*Math.min(4,Math.max(1,(dy-(int)mouth.y())/5)):0;graphics.fill((int)mouth.x()+dx-1,dy,(int)mouth.x()+dx+2,Math.min(dy+3,bottom),isAntiseptic()?0xFF83E5D6:0xFFB0BDB3);}
        }
    }
    private void drawSelectedPart(GuiGraphicsExtractor graphics,int x,int y,int w,int h,double handX,double handY) {
        if(New3dSystem.enabled()) {
            Minigame3dRenderer.draw3dProcedureLimb(graphics, part, (float)handX, (float)handY,patientSkin());
            graphics.nextStratum();
        } else {
            ProcedureVisuals.part(graphics,part,x,y,w,h);
        }
    }
    private String guide() {
        if(New3dSystem.enabled()&&(isAmputation()||isAntiseptic()||isWrap()))
            return Component.translatable("abjection.procedure.spatial."+(isAmputation()?"blade":isWrap()?"wrap":"spray")).getString();
        String suffix=isAmputation()?"amputation":isWrap()?"wrap":kind.injection()?"syringe":isAntiseptic()?"antiseptic":isPotion()?"potion":kind.simpleTool()?"tool":kind==TreatmentKind.SPLINT?(stage==0?"splint_align":"splint_straps"):(stage==0?"tourniquet_fit":"tourniquet_tighten");
        return Component.translatable("abjection.procedure.guide."+suffix).getString();
    }
    private void finish() {
        if(ended)return;
        if(MedicalSupplyPolicy.installation(kind)||isAmputation())
            sendAction(MedicalActionPayload.FINISH,isAmputation()?amputationKeep/10f:0);
        onClose();
    }
    private void stopSyringeLoop() {if(syringeLoop!=null){syringeLoop.close();syringeLoop=null;}}
    private void end() {stopSyringeLoop();cursor.restore();if(!ended){ended=true;sendAction(MedicalActionPayload.END,0);}}
    @Override public void onClose() {
        if(ended)return;
        end();
        if(previous instanceof FieldInventoryScreen field)field.endProcedure(this);
        else if(minecraft.player!=null)minecraft.gui.setScreen(previous);
    }
    @Override public void removed() {handRotation.cancel();end();super.removed();}
    @Override public boolean isPauseScreen() {return false;}
}
