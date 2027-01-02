package com.sandy.arttutor.ui.stack;

import java.util.ArrayList ;
import java.util.List ;
import java.util.Objects ;
import java.util.TreeSet ;
import java.util.function.IntFunction ;

/**
 * Which stages end a pane. The first stage is the paper under the panes;
 * each pane has the paint added from one of these stages to the next.
 */
final class Deck {

    /** @param from the stage it lies on. @param to the last with paint in it. @param group of that stage; null for none */
    record Pane( int from, int to, String group ) {}

    private final List<Integer>        stages ;
    private final IntFunction<String>  groupOf ;
    private final TreeSet<Integer>     ends = new TreeSet<>() ;

    /** A pane for every stage. @param stages in order; the first is the paper */
    Deck( List<Integer> stages, IntFunction<String> groupOf ) {
        this.stages  = List.copyOf( stages ) ;
        this.groupOf = groupOf ;
        if( stages.size() > 1 ) ends.addAll( stages.subList( 1, stages.size() ) ) ;
    }

    /** Joins the panes that follow each other in one group. */
    Deck byGroup() {
        for( int i = 1; i + 1 < stages.size(); i++ ) {
            if( Objects.equals( groupOf.apply( stages.get( i ) ), groupOf.apply( stages.get( i + 1 ) ) ) ) ends.remove( stages.get( i ) ) ;
        }
        return this ;
    }

    List<Pane> getPanes() {
        List<Pane> l = new ArrayList<>() ;
        int from = stages.isEmpty() ? 0 : stages.get( 0 ) ;
        for( int to : ends ) {
            l.add( new Pane( from, to, groupOf.apply( to ) ) ) ;
            from = to ;
        }
        return l ;
    }

    /** The stages a pane is made of. */
    List<Integer> steps( Pane p ) {
        return stages.stream().filter( s -> s > p.from() && s <= p.to() ).toList() ;
    }

    /** Makes a pane for each of its stages. */
    void open( Pane p ) {
        ends.addAll( steps( p ) ) ;
    }

    /** Makes one pane of it and the one under it. */
    void join( Pane p ) {
        if( ends.contains( p.from() ) ) ends.remove( p.from() ) ;
    }

    /** Makes one pane of these and all between them. */
    void join( Pane first, Pane last ) {
        ends.subSet( first.to(), last.to() ).clear() ;
    }

    boolean canJoin( Pane p ) {
        return ends.contains( p.from() ) ;
    }

    /** Where the pane with this stage is; -1 for the paper. */
    int at( int stage ) {
        int i = 0 ;
        if( stages.isEmpty() || stage <= stages.get( 0 ) ) return -1 ;
        for( int to : ends ) {
            if( stage <= to ) return i ;
            i++ ;
        }
        return i - 1 ;
    }

    List<Integer> getEnds() {
        return List.copyOf( ends ) ;
    }

    /** As it was left: only stages it has count, and the last always ends a pane. */
    void setEnds( List<Integer> l ) {
        if( stages.size() < 2 ) return ;
        ends.clear() ;
        ends.add( stages.get( stages.size() - 1 ) ) ;
        for( int s : l ) if( stages.indexOf( s ) > 0 ) ends.add( s ) ;
    }
}
