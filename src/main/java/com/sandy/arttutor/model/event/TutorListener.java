package com.sandy.arttutor.model.event;

/** Receives every change to the model, on the Swing event thread. */
@FunctionalInterface
public interface TutorListener {
    void modelChanged( TutorEvent event ) ;
}
