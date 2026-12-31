package com.sandy.arttutor.ui.display;

/** Which side of the picture the frames are on. */
public enum FramesPlace {
    RIGHT, BOTTOM, LEFT, TOP ;

    /** True if they are in a column. */
    boolean isUpright() {
        return this == RIGHT || this == LEFT ;
    }

    /** True if they come before the picture. */
    boolean isFirst() {
        return this == LEFT || this == TOP ;
    }
}
