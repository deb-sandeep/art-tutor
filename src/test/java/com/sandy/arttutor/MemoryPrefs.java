package com.sandy.arttutor;

import java.util.HashMap ;
import java.util.Map ;
import java.util.prefs.AbstractPreferences ;
import java.util.prefs.Preferences ;
import java.util.prefs.PreferencesFactory ;

/** Preferences that live only as long as the tests, so that they never touch the user's own. */
public class MemoryPrefs implements PreferencesFactory {

    private static final Preferences USER = new Node( null, "" ), SYSTEM = new Node( null, "" ) ;

    @Override public Preferences userRoot()   { return USER ; }
    @Override public Preferences systemRoot() { return SYSTEM ; }

    private static final class Node extends AbstractPreferences {
        private final Map<String, String> values = new HashMap<>() ;
        private final Map<String, Node>   nodes  = new HashMap<>() ;

        Node( AbstractPreferences parent, String name ) { super( parent, name ) ; }

        @Override protected void putSpi( String k, String v )  { values.put( k, v ) ; }
        @Override protected String getSpi( String k )          { return values.get( k ) ; }
        @Override protected void removeSpi( String k )         { values.remove( k ) ; }
        @Override protected void removeNodeSpi()               {}
        @Override protected String[] keysSpi()                 { return values.keySet().toArray( new String[0] ) ; }
        @Override protected String[] childrenNamesSpi()        { return nodes.keySet().toArray( new String[0] ) ; }
        @Override protected AbstractPreferences childSpi( String n ) { return nodes.computeIfAbsent( n, k -> new Node( this, k ) ) ; }
        @Override protected void syncSpi()                     {}
        @Override protected void flushSpi()                    {}
    }
}
