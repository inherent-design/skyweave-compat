package design.inherent.skyweaveprison.world;

/** One continuous player segment, clipped vertically before testing the rounded footprint. */
public record VisitSweep(Position from, Position to, VisitPolicy policy) {
    public record Position(double x,double y,double z) {
        public Position {
            if (!Double.isFinite(x+y+z) || Math.abs(x)>30_000_000 || Math.abs(z)>30_000_000)
                throw new IllegalArgumentException("Unsupported visit coordinates");
        }
    }
    public static VisitSweep sample(VisitPolicy policy, Position previous, Position current) {
        if (previous==null || Math.hypot(previous.x-current.x,previous.z-current.z)>512
                || Math.abs(previous.y-current.y)>512) previous=current;
        return new VisitSweep(previous,current,policy);
    }
    public MainIslands.Cursor query(MainIslands source) {
        if (!policy.enabled()) throw new IllegalStateException("Visit detection disabled");
        int reach=policy.horizontal()+1;
        return source.query((int)Math.floor(Math.min(from.x,to.x))-reach,(int)Math.floor(Math.min(from.z,to.z))-reach,
                (int)Math.ceil(Math.max(from.x,to.x))+reach,(int)Math.ceil(Math.max(from.z,to.z))+reach);
    }
    public boolean touches(MainIslands.Main main) {
        if (!policy.enabled()) return false;
        int margin=policy.horizontal();
        double low=main.minY(), high=main.maxY()+1.0+policy.above();
        double dy=to.y-from.y;
        if (Math.max(from.y,to.y)<low || Math.min(from.y,to.y)>high) return false;
        double a=0,b=1;
        if (dy!=0) {
            double first=(low-from.y)/dy, last=(high-from.y)/dy;
            a=Math.max(a,Math.min(first,last)); b=Math.min(b,Math.max(first,last));
        }
        if (a>b) return false;
        // A rounded rectangle is the union of two strips and four corner discs.
        double x0=main.minX(),x1=main.maxX()+1.0,z0=main.minZ(),z1=main.maxZ()+1.0;
        if (strip(a,b,x0-margin,x1+margin,z0,z1) || strip(a,b,x0,x1,z0-margin,z1+margin)) return true;
        double dx=to.x-from.x,dz=to.z-from.z,length=dx*dx+dz*dz;
        for (double x:new double[]{x0,x1}) for (double z:new double[]{z0,z1}) {
            double t=length==0 ? a : Math.clamp(((x-from.x)*dx+(z-from.z)*dz)/length,a,b);
            if (Math.hypot(from.x+dx*t-x,from.z+dz*t-z)<=margin) return true;
        }
        return false;
    }
    private boolean strip(double a,double b,double x0,double x1,double z0,double z1) {
        double dx=to.x-from.x,dz=to.z-from.z;
        if (dx==0) { if (from.x<x0 || from.x>x1) return false; }
        else {
            double u=(x0-from.x)/dx,v=(x1-from.x)/dx;
            a=Math.max(a,Math.min(u,v)); b=Math.min(b,Math.max(u,v));
        }
        if (dz==0) return a<=b && from.z>=z0 && from.z<=z1;
        double u=(z0-from.z)/dz,v=(z1-from.z)/dz;
        return Math.max(a,Math.min(u,v))<=Math.min(b,Math.max(u,v));
    }
}
