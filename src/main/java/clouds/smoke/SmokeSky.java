package clouds.smoke;

import java.util.*;
import net.minecraft.client.*;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.state.level.*;
import net.minecraft.client.renderer.texture.*;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.*;
import org.joml.Quaternionf;
import org.joml.Vector4fc;

public final class SmokeSky {

    private static final int TILE=96;
    private static final Identifier[] SMOKE=new Identifier[4];
    static {for(int i=0;i<SMOKE.length;i++)SMOKE[i]=Identifier.fromNamespaceAndPath("immersive_clouds","puff_"+i);}
    public static final SmokeSky INSTANCE=new SmokeSky();
    private static final class Bank {
        final int tx,tz;
        final List<Puff> puffs;
        List<Puff> fine=List.of();
        final AABB bounds;
        final double gatherX,gatherZ,cx,cz;
        float wet, previousWet;
        Bank(int tx,int tz,double cx,double cz,List<Puff> puffs){
            this.tx=tx;this.tz=tz;this.puffs=puffs;this.cx=cx;this.cz=cz;
            // Four neighboring banks share a storm center in drifting cloud coordinates.
            int gx=Math.floorDiv(tx,2)*2,gz=Math.floorDiv(tz,2)*2;
            SplittableRandom storm=new SplittableRandom(key(gx,gz)^0x96E8FEB86659FD93L);
            gatherX=.40*((gx+1.0)*TILE+storm.nextDouble(-10,10)-cx);
            gatherZ=.40*((gz+1.0)*TILE+storm.nextDouble(-10,10)-cz);
            double x0=Double.POSITIVE_INFINITY,y0=x0,z0=x0,x1=-x0,y1=x1,z1=x1;
            for(Puff p:puffs){
                double reach=2*p.radius+4;
                x0=Math.min(x0,p.x-reach);x1=Math.max(x1,p.x+reach);
                y0=Math.min(y0,p.y-reach);y1=Math.max(y1,p.y+reach);
                z0=Math.min(z0,p.z-reach);z1=Math.max(z1,p.z+reach);
            }
            bounds=new AABB(x0,y0,z0,x1,y1,z1);
        }
        void addDetail(){
            SplittableRandom r=new SplittableRandom(key(tx,tz)^0xD1B54A32D192ED03L);
            fine=new ArrayList<>(puffs.size()*2);
            for(Puff p:puffs){
                double y=r.nextDouble(-1,1),a=r.nextDouble(2*Math.PI);
                double ring=Math.sqrt(1-y*y),offset=p.radius*.69;
                for(int sign=-1;sign<=1;sign+=2){
                    Puff child=new Puff(p.x+sign*offset*ring*Math.cos(a),p.y+sign*offset*y,p.z+sign*offset*ring*Math.sin(a),
                        .63f*p.radius,p.shade,1+r.nextInt(3));
                    child.detail=true; fine.add(child);
                }
            }
        }
    }
    private final HashMap<Long,Bank> banks=new HashMap<>();
    private final BlockAir blocks=new BlockAir();
    // Quarter-block depth bins give linear-time back-to-front emission.
    private final Puff[] layers=new Puff[512*4+1];
    private final TextureAtlasSprite[] sprites=new TextureAtlasSprite[SMOKE.length];
    private int loadedX,loadedZ,loadedRadius=-1;
    private ClientLevel world;
    private int tick,range,previousDensity,previousSize,previousHeight;
    private double phase,base,eyeX,eyeY,eyeZ;

    private double frontProgress, frontX, frontZ;
    private boolean frontReady;
    private static final int STORM_DROP=16;

    private void advanceFront(Vec3 camera){
        double target=world.getRainLevel(1);
        if(!frontReady){
            frontProgress=target;
            frontReady=true;
            frontX=camera.x;
            frontZ=camera.z;
        }
        if((frontProgress==0 && target>0) || (frontProgress==1 && target<1)){
            frontX=camera.x;
            frontZ=camera.z;
        }
        frontProgress+=Math.max(-1.0/480,Math.min(1.0/480,target-frontProgress));
    }

    private float wetness(Bank bank){
        if(frontProgress<=0 || frontProgress>=1)return (float)frontProgress;
        double x=(bank.tx+.5)*TILE-phase-frontX, z=(bank.tz+.5)*TILE-frontZ;
        // A bounded delay keeps distant banks continuous when the front finishes.
        double delay=.5-.5*Math.tanh((x*.94+z*.34+22*Math.sin(z/180))/230);
        double edge=Math.max(0,Math.min(1,3*frontProgress-2*delay));
        return (float)(edge*edge*(3-2*edge));
    }

    private static float stormScale(float wet){return 1+.85f*wet;}
    private static long key(int x,int z){return (long)x<<32 ^ (z&0xffffffffL);}
    private static int tile(double value){return (int)Math.floor(value/TILE);}

    private static Bank generate(int tx,int tz) {
        SplittableRandom r=new SplittableRandom(tx*0x9e3779b97f4a7c15L ^ Long.rotateLeft(tz*0xd1b54a32d192ed03L,27));
        List<Puff> points=new ArrayList<>();
        double cx=(tx+.5)*TILE+r.nextDouble(-15,15),cz=(tz+.5)*TILE+r.nextDouble(-15,15);
        double angle=r.nextDouble(2*Math.PI),cy=r.nextDouble(-11,13),scale=r.nextDouble(.74,1.30);
        int count=r.nextInt(3,7);
        for(int l=0;l<count;l++){
            double t=(l/(count-1.0)-.5)*51*scale;
            double lx=cx+t*Math.cos(angle)+r.nextDouble(-7,7),lz=cz+t*Math.sin(angle)+r.nextDouble(-7,7);
            double size=scale*r.nextDouble(12,23);
            double ly=cy+r.nextDouble(-3,5)+size*.28;
            int pieces=Math.max(1,Math.round(((int)(size*size*.095)+6)*CloudOption.DENSITY.current/100f));
            for(int i=0;i<pieces;i++){
                double u=r.nextDouble(-1,1),a=r.nextDouble(2*Math.PI),rad=Math.cbrt(r.nextDouble());
                double ring=Math.sqrt(1-u*u)*rad;
                double dx=ring*Math.cos(a),dz=ring*Math.sin(a),dy=u*rad;
                float radius=(float)(r.nextDouble(5.0,8.5)*scale*CloudOption.SIZE.current/100.0);
                points.add(new Puff(lx+size*dx,ly+size*.80*dy,lz+size*dz,radius,
                    (float)Math.max(0,Math.min(1,.54+.39*dy-.17*dx+.08*dz)),r.nextInt(SMOKE.length)));
            }
        }
        return new Bank(tx,tz,cx,cz,points);
    }

    public void tick(){
        Minecraft mc=Minecraft.getInstance();
        if(mc.level!=world){world=mc.level; banks.clear(); blocks.clear(); tick=0; frontReady=false;}
        if(world==null || mc.getCameraEntity()==null || !world.dimension().equals(Level.OVERWORLD) || mc.options.cloudStatus().get()==CloudStatus.OFF){
            banks.clear();frontReady=false;return;
        }
        if(previousDensity!=CloudOption.DENSITY.current || previousSize!=CloudOption.SIZE.current || previousHeight!=CloudOption.HEIGHT.current){
            banks.clear();
            blocks.clear();
            previousDensity=CloudOption.DENSITY.current;
            previousSize=CloudOption.SIZE.current;
            previousHeight=CloudOption.HEIGHT.current;
        }
        tick++;
        Vec3 camera=mc.getCameraEntity().position();
        phase=world.getLevelData().getGameTime()*.045;
        base=world.environmentAttributes().getValue(EnvironmentAttributes.CLOUD_HEIGHT,camera)+CloudOption.HEIGHT.current;
        advanceFront(camera);
        range=Math.min(512,Math.max(96,mc.options.cloudRange().get()*16));
        int cx=tile(camera.x+phase),cz=tile(camera.z),n=(range+TILE-1+120)/TILE+1;
        if(banks.isEmpty() || loadedX!=cx || loadedZ!=cz || loadedRadius!=n){
            updateBanks(cx,cz,n);
            loadedX=cx;loadedZ=cz;loadedRadius=n;
        }
        blocks.expire(tick);
        for(Bank b:banks.values()){
            b.previousWet=b.wet;
            b.wet=wetness(b);
            double shiftX=b.gatherX*b.wet,shiftZ=b.gatherZ*b.wet;
            double dx=(b.tx+.5)*TILE-camera.x-phase+shiftX,dz=(b.tz+.5)*TILE-camera.z+shiftZ;
            double dy=Math.max(0,Math.abs(camera.y-base+STORM_DROP*b.wet)-80);
            double distance2=dx*dx+dz*dz+dy*dy;
            if(distance2<248*248 && b.fine.isEmpty())b.addDetail();
            else if(distance2>280*280 && !b.fine.isEmpty())b.fine=List.of();
            if(distance2>(range+195)*(range+195))continue;
            sampleBlocks(b,b.puffs,b.tx+b.tz,shiftX,base-STORM_DROP*b.wet,shiftZ);
            sampleBlocks(b,b.fine,b.tx+b.tz+5,shiftX,base-STORM_DROP*b.wet,shiftZ);
        }
        for(Entity entity:world.entitiesForRendering()){
            if(entity.isRemoved() || entity.isSpectator() || entity instanceof Display || entity instanceof Marker
                || entity instanceof Interaction || entity instanceof AreaEffectCloud)continue;
            double mid=entity.getBbHeight()*.5;
            double ey=entity.getY()+mid-base, sy=entity.yo+mid-base;
            if(Math.min(sy,ey)>145 || Math.max(sy,ey)<-126-STORM_DROP)continue;
            double ax=entity.xo+phase, bx=entity.getX()+phase, az=entity.zo,bz=entity.getZ();
            double dx=bx-ax, dy=ey-sy, dz=bz-az, travel=dx*dx+dy*dy+dz*dz;
            boolean projectile=entity instanceof Projectile;
            if(projectile && travel<.0001)continue;
            if(entity.tickCount==0 || travel>(projectile?256*256:64*64)){ax=bx;az=bz;sy=ey;}
            double hole;
            if(entity instanceof Player player)hole=player.isFallFlying()?6.5:2.3;
            else if(projectile)hole=Math.min(4,1.15+entity.getBbWidth()*.7+Math.min(2,Math.sqrt(travel))*.28);
            else hole=Math.min(9,Math.max(.8,Math.max(mid,entity.getBbWidth()*.5)+.8));
            for(int z=tile(Math.min(az,bz)-230);z<=tile(Math.max(az,bz)+230);z++)
                for(int x=tile(Math.min(ax,bx)-230);x<=tile(Math.max(ax,bx)+230);x++){
                    Bank b=banks.get(key(x,z));if(b==null)continue;
                    float before=stormScale(b.previousWet),now=stormScale(b.wet);
                    double startX=b.cx+(ax-b.gatherX*b.previousWet-b.cx)/before,endX=b.cx+(bx-b.gatherX*b.wet-b.cx)/now;
                    double startZ=b.cz+(az-b.gatherZ*b.previousWet-b.cz)/before,endZ=b.cz+(bz-b.gatherZ*b.wet-b.cz)/now;
                    double startY=(sy+STORM_DROP*b.previousWet)/before,endY=(ey+STORM_DROP*b.wet)/now;
                    if(!b.bounds.intersects(Math.min(startX,endX)-hole,Math.min(startY,endY)-hole,Math.min(startZ,endZ)-hole,
                        Math.max(startX,endX)+hole,Math.max(startY,endY)+hole,Math.max(startZ,endZ)+hole))continue;
                    for(Puff p:b.puffs)p.sweep(startX,startY,startZ,endX,endY,endZ,hole/now,tick);
                    for(Puff p:b.fine)p.sweep(startX,startY,startZ,endX,endY,endZ,hole/now,tick);
                }
        }
    }

    private void updateBanks(int cx,int cz,int n){
        banks.values().removeIf(b->Math.abs(b.tx-cx)>n || Math.abs(b.tz-cz)>n);
        for(int z=cz-n;z<=cz+n;z++)for(int x=cx-n;x<=cx+n;x++){
            long k=key(x,z);
            if(!banks.containsKey(k)){
                Bank bank=generate(x,z);
                bank.wet=wetness(bank);
                banks.put(k,bank);
            }
        }
    }

    private void sampleBlocks(Bank bank,List<Puff> puffs,int seed,double shiftX,double bankHeight,double shiftZ){
        int start=tick==1?0:Math.floorMod(-seed-tick,16);
        for(int i=start;i<puffs.size();i+=tick==1?1:16){
            Puff p=puffs.get(i);
            p.previousClearance=p.clearance;p.fromX=p.awayX;p.fromY=p.awayY;p.fromZ=p.awayZ;
            float growth=stormScale(bank.wet);
            blocks.sample(world,p,bank.cx+(p.x-bank.cx)*growth-phase+shiftX,bankHeight+p.y*growth,
                bank.cz+(p.z-bank.cz)*growth+shiftZ,tick,growth);p.sampled=tick;
        }
    }

    private void queue(Bank b,List<Puff> puffs, double maxDistance,org.joml.Vector3fc forward,float wet,double shiftX,double shiftZ){
        float growth=stormScale(wet);
        for(Puff p:puffs){
            double dy=p.y*growth-eyeY-STORM_DROP*wet;
            double dx=b.cx-eyeX+(p.x-b.cx)*growth+shiftX,dz=b.cz-eyeZ+(p.z-b.cz)*growth+shiftZ;
            double sq=dx*dx+dy*dy+dz*dz;
            if(sq>=maxDistance*maxDistance)continue;
            if(dx*forward.x()+dy*forward.y()+dz*forward.z() < -p.radius*growth*1.42-4)continue;
            p.drawWet=wet;p.drawY=(float)dy;
            p.drawX=(float)dx;p.drawZ=(float)dz;
            p.drawDistance=(float)Math.sqrt(sq);
            int bin=Math.min(layers.length-1,(int)(p.drawDistance*4));
            p.nextVisible=layers[bin];layers[bin]=p;
        }
    }

    public void draw(ParticlesRenderState state,Frustum frustum,Camera camera,float partial){
        if(world==null || world!=Minecraft.getInstance().level || banks.isEmpty())return;
        Vec3 eye=camera.position();
        double wind=phase+partial*.045;
        eyeX=eye.x+wind;eyeY=eye.y-base;eyeZ=eye.z;
        TextureAtlas atlas=Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(net.minecraft.data.AtlasIds.PARTICLES);

        for(int i=0;i<sprites.length;i++)sprites[i]=atlas.getSprite(SMOKE[i]);
        Vector4fc tint=world.environmentAttributes().getValue(EnvironmentAttributes.CLOUD_COLOR,eye);
        float thunder=world.getThunderLevel(partial);

        Arrays.fill(layers,null);
        for(Bank b:banks.values()){
            float wet=b.previousWet+(b.wet-b.previousWet)*partial;
            double shiftX=b.gatherX*wet,shiftZ=b.gatherZ*wet;
            float growth=stormScale(wet);
            AABB box=b.bounds;
            double x=b.cx+shiftX-wind,y=base-STORM_DROP*wet,z=b.cz+shiftZ;
            if(!frustum.isVisible(new AABB(x+(box.minX-b.cx)*growth,y+box.minY*growth,z+(box.minZ-b.cz)*growth,
                x+(box.maxX-b.cx)*growth,y+box.maxY*growth,z+(box.maxZ-b.cz)*growth)))continue;
            queue(b,b.puffs,range,camera.forwardVector(),wet,shiftX,shiftZ);
            queue(b,b.fine,Math.min(144,range),camera.forwardVector(),wet,shiftX,shiftZ);
        }
        QuadParticleRenderState group=new QuadParticleRenderState();
        Quaternionf q=camera.rotation();
        for(int bin=range*4;bin>=0;bin--)for(Puff p=layers[bin],next;p!=null;p=next){
            next=p.nextVisible;p.nextVisible=null;
            double d=p.drawDistance;
            float near=(float)Math.max(0,Math.min(1,(144-d)/48));
            float t=p.sampled==tick?partial:1;
            float clearance=p.previousClearance+(p.clearance-p.previousClearance)*t;
            float scale=p.detail?near:1-.37f*near;
            float growth=stormScale(p.drawWet);
            float size=p.radius*growth*scale*Math.min(clearance,1-p.openingAt(tick+partial));
            float alpha=(float)(.96*(CloudOption.OPACITY.current/100.0)*Math.min(1,(range-d)/48)*Math.min(1,d/3)*Math.min(1,size/1.3));
            if(size<.15 || alpha<.035)continue;
            float shade=p.shade;
            float gloom=1-p.drawWet*(.40f+.14f*thunder);
            float red=gloom*tint.x()*(.47f+.51f*shade);
            float green=gloom*tint.y()*(.56f+.43f*shade);
            float blue=gloom*tint.z()*(.68f+.32f*shade);
            int color=(Math.round(alpha*255)<<24)|(channel(red)<<16)|(channel(green)<<8)|channel(blue);
            TextureAtlasSprite s=sprites[p.sprite];
            group.add(SingleQuadParticle.Layer.TRANSLUCENT,
                (float)(p.drawX+growth*(p.fromX+(p.awayX-p.fromX)*t)),
                (float)(p.drawY+growth*(p.fromY+(p.awayY-p.fromY)*t)),
                (float)(p.drawZ+growth*(p.fromZ+(p.awayZ-p.fromZ)*t)),
                q.x,q.y,q.z,q.w,size,s.getU0(),s.getU1(),s.getV0(),s.getV1(),color,LightCoordsUtil.FULL_BRIGHT);
        }
        if(!group.isEmpty())state.add(group);
    }
    private static int channel(float v){return Math.max(0,Math.min(255,Math.round(v*255)));}
}
