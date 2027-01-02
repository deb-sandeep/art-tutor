package com.sandy.arttutor.ui.stack;

import java.util.Arrays ;
import java.util.List ;
import java.util.function.IntPredicate ;

/** Which panes lie on each other as one for now. The deck itself stays as it is. */
final class Merging {

    private Merging() {}

    /**
     * @param groups   each pane's section; null for none
     * @param in       whether a pane is in the stack at all
     * @param standing how many panes of the deck are there
     * @param sections the panes of a section are one as soon as a later pane is there
     * @param most     how many of the latest stay apart, those before them being one; 0 for all. Once fewer
     *                 panes than this are still to come, only so many stay apart: the stack closes up, and is one at the end
     * @param growing  whether the uppermost pane that is there isn't all there yet, and so counts as still to come
     * @return for each pane the place in the stack, from 0; panes of one place are one. -1 for those that aren't in
     */
    static int[] places( List<String> groups, IntPredicate in, int standing, boolean sections, int most, boolean growing ) {
        int n = groups.size(), place = -1, block = -1, before = -1 ;
        int[] out = new int[n], blocks = new int[n] ;
        for( int i = 0; i < n; i++ ) {
            if( i == 0 || groups.get( i ) == null || !groups.get( i ).equals( groups.get( i - 1 ) ) ) block++ ;
            blocks[i] = block ;
        }
        int now = standing > 0 && standing <= n ? blocks[standing - 1] : -1, there = 0, left = growing ? 1 : 0 ;
        for( int i = 0; i < n; i++ ) {
            out[i] = -1 ;
            if( !in.test( i ) ) continue ;
            if( !( sections && before == blocks[i] && blocks[i] < now ) ) place++ ;
            before = blocks[i] ;
            out[i] = place ;
            if( i < standing ) there = place + 1 ;
            else               left++ ;
        }
        int less = most > 0 ? Math.max( 0, there - Math.min( most, left ) - 1 ) : 0 ;
        return less == 0 ? out : Arrays.stream( out ).map( p -> p < 0 ? -1 : Math.max( 0, p - less ) ).toArray() ;
    }
}
