package lhs.finalproject;

/**
 * Creates a camera object in 3D space to run on Viewer.java.
 * Have parameters position and field of view (fov).
 */
public class Camera {
    private Vector position;
    private double fov;

    /**
     * Constructor for Camera class creating a camera object with specified parameters.
     * @param position
     * @param fov
     */
    public Camera(Vector position, double fov) {
        this.position = position;
        this.fov = fov;
    }

    /**
     * Default constructor for the Camera, initializing basic values for the parameters
     */
    public Camera() {
        this(new Vector(0,5,0), 60); // Viewer.java overrides this im pretty sure
    }

    /**
     * Getter method for returning the position vector.
     * @return
     */
    public Vector getPosition() {
        return position;
    }

    /**
     * Getter method for returning the fov value.
     * @return
     */
    public double getFov() {
        return fov;
    }

    /**
     * Setter method for setting the position vector of the camera.
     * @param position
     */
    public void setPosition(Vector position) {
        this.position = position;
    }

    /**
     * Setter method for setting the fox of the camera.
     * @param fov
     */
    public void setFov(double fov) {
        this.fov = fov;
    }

    /**
     * Calculates mathematical 3D projection of a point (represented as a vector) onto a 2D screen based on the camera's position and fov.
     * @param point
     * @param screenWidth
     * @param screenHeight
     * @return
     */
    public double[] project(Vector point, int screenWidth, int screenHeight) {
        Vector forward=new Vector(0,0,0).subtract(this.position).normalize();
        Vector worldUp=new Vector(0,1,0);
        Vector right=forward.cross(worldUp).normalize();
        Vector up=right.cross(forward).normalize();
        Vector translated = point.subtract(this.position);
        double x=translated.dot(right);
        double y=translated.dot(up);
        double z=translated.dot(forward);


        if (z<=0) { return null; }

        double fovRadians=Math.toRadians(this.fov);
        double projectionPlaneDistance = 1.0/Math.tan(fovRadians/2.0);
        double projectedX=(x*projectionPlaneDistance)/z;
        double projectedY=(y*projectionPlaneDistance)/z;
        double aspectRatio=(double) screenWidth/screenHeight;

        int xa=(int) ((projectedX/aspectRatio+1.0)*screenWidth/2.0);
        int ya=(int) ((1.0-projectedY)*screenHeight/2.0);

        
        return new double[] {xa,ya};
    }
}


