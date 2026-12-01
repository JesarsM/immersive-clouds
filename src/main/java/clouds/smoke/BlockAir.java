package clouds.smoke;

import java.util.Arrays;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;

/** Cache solid four-block cells per chunk section; a bridge only occupies its own altitude. */
final class BlockAir {
    private record Mask(long bits,int time) {}
    private final Long2ObjectOpenHashMap<Mask> cache=new Long2ObjectOpenHashMap<>();
    // Adjacent puffs repeatedly sample the same sections. Keep the recent masks
    // directly addressable, and check the full key and age before reusing one.
    private final long[] keys=new long[64*64*16];
    private final Mask[] recent=new Mask[keys.length];
    private double nearX,nearY,nearZ;

    void clear(){cache.clear();Arrays.fill(recent,null);}
    void expire(int tick){if(tick%80==0)cache.values().removeIf(m->tick-m.time>40);}

    void sample(ClientLevel world,Puff p,double x,double y,double z,int tick,float growth) {
        double reach=p.radius*growth*1.42+2;
        double d=distance(world,x,y,z,reach,tick);
        double push=Math.min(3,Math.max(0,reach-d)*0.65);
        p.awayX=p.awayY=p.awayZ=0;
        if(d>0.01 && push>0.01) {
            p.awayX=nearX/d*push;p.awayY=nearY/d*push;p.awayZ=nearZ/d*push;
            d=distance(world,x+p.awayX,y+p.awayY,z+p.awayZ,reach,tick);
        }
        p.awayX/=growth;p.awayY/=growth;p.awayZ/=growth;
        p.clearance=(float)Math.max(0,Math.min(1,(d-.15)/(p.radius*growth*1.42)));
    }

    private double distance(ClientLevel world,double x,double y,double z,double limit,int tick) {
        int minX=(int)Math.floor(x-limit)>>4, maxX=(int)Math.floor(x+limit)>>4;
        int minY=(int)Math.floor(y-limit)>>4, maxY=(int)Math.floor(y+limit)>>4;
        int minZ=(int)Math.floor(z-limit)>>4, maxZ=(int)Math.floor(z+limit)>>4;
        double best=limit*limit;
        nearX=nearY=nearZ=0;
        for(int sz=minZ;sz<=maxZ;sz++) for(int sx=minX;sx<=maxX;sx++) for(int sy=minY;sy<=maxY;sy++){
            long bits=mask(world,sx,sy,sz,tick);
            while(bits!=0){
                int bit=Long.numberOfTrailingZeros(bits); bits&=bits-1;
                int bx=sx*16+(bit&3)*4, bz=sz*16+((bit>>2)&3)*4, by=sy*16+(bit>>4)*4;
                double dx=x-Math.max(bx,Math.min(bx+4,x)),dy=y-Math.max(by,Math.min(by+4,y)),dz=z-Math.max(bz,Math.min(bz+4,z));
                double sq=dx*dx+dy*dy+dz*dz;
                if(sq<best){best=sq;nearX=dx;nearY=dy;nearZ=dz;if(best==0)return 0;}
            }
        }
        return Math.sqrt(best);
    }

    private long mask(ClientLevel world,int sx,int sy,int sz,int tick){
        long key=BlockPos.asLong(sx,sy,sz);
        int slot=((sz&63)<<10)|((sx&63)<<4)|(sy&15);
        Mask cached=recent[slot];
        if(cached!=null && keys[slot]==key && tick-cached.time<12)return cached.bits;
        keys[slot]=key;
        recent[slot]=cached=cache.get(key);
        if(cached!=null && tick-cached.time<12)return cached.bits;
        long bits=0;
        if(!world.isOutsideBuildHeight(sy*16)){
            LevelChunk chunk=world.getChunkSource().getChunk(sx,sz,ChunkStatus.FULL,false);
            if(chunk!=null && !chunk.getSection(world.getSectionIndex(sy*16)).hasOnlyAir()){
                for(int bit=0;bit<64;bit++){
                    int x=sx*16+(bit&3)*4,z=sz*16+((bit>>2)&3)*4,y=sy*16+(bit>>4)*4;
                    if(!world.noBlockCollision(null,new AABB(x+.001,y+.001,z+.001,x+3.999,y+3.999,z+3.999)))bits|=1L<<bit;
                }
            }
        }
        Mask refreshed=new Mask(bits,tick);
        recent[slot]=refreshed;
        cache.put(key,refreshed);
        return bits;
    }
}
