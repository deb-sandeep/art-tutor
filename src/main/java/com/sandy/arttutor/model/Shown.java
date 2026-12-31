package com.sandy.arttutor.model;

/** What the display panel shows: the current stage, or one of the two pictures it is compared with. */
public enum Shown {

    STAGE( "Stage" ), REFERENCE( "Original" ), FINAL( "Final painting" ) ;

    private final String title ;

    Shown( String title ) {
        this.title = title ;
    }

    public String title() {
        return title ;
    }
}
