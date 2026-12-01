package clouds.smoke;

final class Puff {
    final double x,y,z;
    final float radius, shade;
    final int sprite;
    float clearance=1, previousClearance=1;
    double awayX,awayY,awayZ;
    double fromX,fromY,fromZ;
    float opening;
    int disturbed=-1000;
    int sampled=-100;
    boolean detail;
    Puff nextVisible;
    float drawDistance, drawWet, drawX, drawY, drawZ;
    Puff(double x,double y,double z,float radius,float shade,int sprite) {
        this.x=x; this.y=y; this.z=z; this.radius=radius; this.shade=shade; this.sprite=sprite;
    }

    float openingAt(double now) {
        double t=Math.min(1,Math.max(0,(now-disturbed-32)/46.0));
        return (float)(opening*(1-t*t*(3-2*t)));
    }

    void sweep(double ax,double ay,double az,double bx,double by,double bz,double hole,int tick) {
        double vx=bx-ax,vy=by-ay,vz=bz-az;
        double px=x+awayX-ax,py=y+awayY-ay,pz=z+awayZ-az;
        double t=Math.max(0,Math.min(1,(px*vx+py*vy+pz*vz)/Math.max(.0001,vx*vx+vy*vy+vz*vz)));
        double dx=px-t*vx,dy=py-t*vy,dz=pz-t*vz;
        double dist2=dx*dx+dy*dy+dz*dz;
        double reach=hole+radius*1.42;
        if(dist2>=reach*reach)return;
        double dist=Math.sqrt(dist2);
        float cut=(float)Math.max(0,Math.min(1,1-(dist-hole)/(radius*1.42)));
        if(cut<=0)return;
        float previous=openingAt(tick);
        if(cut>=previous) { opening=cut; disturbed=tick; }
    }
}
