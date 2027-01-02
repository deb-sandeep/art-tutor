package com.sandy.arttutor.ui.stack;

/**
 * Where panes are seen on the screen. They stand parallel, around the middle
 * of the picture, and the stack is turned before the eye. Lengths are in the
 * dots of the pictures.
 *
 * @param width  of the pictures
 * @param yaw    in radians; the stack turned to the side
 * @param pitch  turned up or down
 * @param eye    the distance of the eye from the middle
 * @param scale  of the screen; cx, cy is where the middle of the stack is on it
 * @param middle the height in the stack that stays in the middle
 */
record Camera( int width, int height, double yaw, double pitch, double eye, double scale, double cx, double cy, double middle ) {

    Camera withScreen( double scale, double cx, double cy ) {
        return new Camera( width, height, yaw, pitch, eye, scale, cx, cy, middle ) ;
    }

    /** From a pane's dots to the screen: a 3 × 3 matrix, by rows, with a division by the last. @param z the pane's height in the stack */
    double[] toScreen( double z ) {
        double cosY = Math.cos( yaw ), sinY = Math.sin( yaw ), cosP = Math.cos( pitch ), sinP = Math.sin( pitch ) ;
        z -= middle ;
        double[] m = { eye * cosY, 0, eye * z * sinY,
                       eye * sinY * sinP, eye * cosP, -eye * z * cosY * sinP,
                       sinY * cosP, -sinP, eye - z * cosY * cosP } ;
        for( int c = 0; c < 3; c++ ) {
            m[c]     = m[c]     * scale + cx * m[6 + c] ;
            m[3 + c] = m[3 + c] * scale + cy * m[6 + c] ;
        }
        for( int r = 0; r < 3; r++ ) m[3 * r + 2] -= m[3 * r] * width / 2 + m[3 * r + 1] * height / 2 ;       // dots count from a corner
        return m ;
    }

    static double[] inverse( double[] m ) {
        double a = m[4] * m[8] - m[5] * m[7], b = m[5] * m[6] - m[3] * m[8], c = m[3] * m[7] - m[4] * m[6] ;
        double d = 1 / ( m[0] * a + m[1] * b + m[2] * c ) ;
        return new double[]{ a * d, ( m[2] * m[7] - m[1] * m[8] ) * d, ( m[1] * m[5] - m[2] * m[4] ) * d,
                             b * d, ( m[0] * m[8] - m[2] * m[6] ) * d, ( m[2] * m[3] - m[0] * m[5] ) * d,
                             c * d, ( m[1] * m[6] - m[0] * m[7] ) * d, ( m[0] * m[4] - m[1] * m[3] ) * d } ;
    }

    static double[] apply( double[] m, double x, double y ) {
        double w = m[6] * x + m[7] * y + m[8] ;
        return new double[]{ ( m[0] * x + m[1] * y + m[2] ) / w, ( m[3] * x + m[4] * y + m[5] ) / w } ;
    }

    /** The corners of a pane on the screen, clockwise from the top left: x, y, x, y… */
    double[] corners( double z ) {
        double[] m = toScreen( z ), out = new double[8] ;
        for( int i = 0; i < 4; i++ ) {
            double[] p = apply( m, i == 1 || i == 2 ? width : 0, i > 1 ? height : 0 ) ;
            out[2 * i]     = p[0] ;
            out[2 * i + 1] = p[1] ;
        }
        return out ;
    }

    /** The dot of a pane that is seen at a point of the screen; may be outside it. */
    double[] dotAt( double z, double x, double y ) {
        return apply( inverse( toScreen( z ) ), x, y ) ;
    }
}
