package com.sandy.arttutor.ui.wizard;

import javax.swing.JComponent ;

/** One page of the wizard. */
interface WizardStep {

    /** What a step may ask of the wizard around it. */
    interface Wizard {
        com.sandy.arttutor.io.Workspace workspace() ;
        /** The tutorial being made; null until the first step is done. */
        com.sandy.arttutor.create.Draft draft() ;
        void setDraft( com.sandy.arttutor.create.Draft d ) ;
        /** Something changed: saves the draft and checks again whether Next is possible. */
        void changed() ;
        /** Shows work under way; the buttons wait. @param share 0–1, or negative if unknown */
        void busy( String what, double share ) ;
        /** The work is over. @param problem what went wrong; null if nothing did */
        void idle( String problem ) ;
        void finished() ;
    }

    String name() ;

    /** One line on what to do here. */
    String help() ;

    JComponent component() ;

    /** The step came on screen. */
    void enter() ;

    /** Why Next isn't possible yet; null if it is. */
    String blocked() ;

    /** Next was pressed: does the step's last work, then runs proceed (perhaps later). */
    default void next( Runnable proceed ) {
        proceed.run() ;
    }

    default String nextLabel() {
        return "Next" ;
    }

    /** True if the page shows how far its work has got, so that the bar at the bottom needn't. */
    default boolean showsProgress() {
        return false ;
    }

    /** Stops any background work. */
    default void cancel() {}
}
