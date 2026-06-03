package lhs.finalproject;

/**
 * Implements a vector and necessary computations in java, hardcoded to only 3D vectors (for sake of 
 * Viewer.java and Camera.java, both of which are obviously in 3D, like the real-world).
 */
public class Vector {
    //fields w/ x y and z coordinates
    private double x, y, z;

    /**
     * Constructor for Vector class, with input parameters.
     * @param x
     * @param y
     * @param z
     */
    public Vector(double x, double y, double z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    /**
     * Constructor for Vector class with default values, which is a null vector of (x,y,z)=(0,0,0).
     */
    public Vector() {
        this(0, 0, 0);
    }

    /**
     * Copies a vector, with input parameter of the vector the same.
     * @param r
     */
    public Vector(Vector r) {
        this(r.x, r.y, r.z);
    }

    /**
     * Getter for x
     * @return
     */ 
    public double getx() {
        return x;
    }

    /**
     * Getter for y
     * @return
     */
    public double gety() {
        return y;
    }

    /**
     * Getter for z
     * @return
     */
    public double getz() {
        return z;
    }
    
    /**
     * Setter for x
     * @param x
     */ 
    public void setx(double x) {
        this.x = x;
    }

    /**
     * Setter for y
     * @param y
     */
    public void sety(double y) {
        this.y = y;
    }

    /**
     * Setter for z
     * @param z
     */
    public void setz(double z) {
        this.z = z;
    }

    /**
     * Adds two vectors together, returning the sum.
     * @param other
     * @return
     */ 
    public Vector add(Vector other) {
        return new Vector(x+other.x, y+other.y, z+other.z);
    }

    /**
     * Subtracts two vectors, returning the difference.
     * @param other
     * @return
     */
    public Vector subtract(Vector other) {
        return new Vector(x-other.x, y-other.y, z-other.z);
    }

    /**
     * Multiplies a vector by a scalar, returning the scaled vector.
     * @param k
     * @return
     */
    public Vector multiply(double k) {
        return new Vector(x*k, y*k,z*k);
    }

    /**
     * Returns the dot product of two vectors.
     * @param other
     * @return
     */
    public double dot(Vector other) {
        return (x*other.x)+(y*other.y)+(z*other.z);
    }

    /**
     * Returns the cross product of two vectors.
     * @param other
     * @return
     */
    public Vector cross(Vector other) {
        return new Vector(y*other.z - z*other.y, z*other.x - x*other.z, x*other.y - y*other.x);
    }

    /**
     * Returns a unit vector in the same direction.
     * @return
     */
    public Vector normalize() {
        double mag = magnitude();
        return new Vector(x / mag, y / mag, z / mag);
    }
    
    /**
     * Returns the magnitude (length) of the vector.
     * @return
     */
    public double magnitude() {
        return Math.sqrt(x * x + y * y + z * z);
    }

    /**
     * Returns the distance between this vector and another vector.
     * @param other
     * @return
     */
    public double distance(Vector other) {
        return subtract(other).magnitude();
    }

    /**
     * Returns the string representation of the vector. Can be used in Viewer.java for displaying/debugging purposes.
     * @return
     */
    @Override
    public String toString() {
        return String.format("Vector3D(%.2f, %.2f, %.2f)", x, y, z);
    }
}


