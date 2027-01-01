package com.sandy.arttutor.ui.common;

import org.junit.Test ;

import java.io.File ;
import java.util.List ;

import static org.junit.Assert.assertEquals ;

public class FinderTest {

    @Test
    public void selectsTheFilesRatherThanOpeningThem() {
        assertEquals( List.of( "/usr/bin/open", "-R", "/a b/1.png", "/a b/2.png" ),
                      Finder.command( List.of( new File( "/a b/1.png" ), new File( "/a b/2.png" ) ) ) ) ;
    }
}
