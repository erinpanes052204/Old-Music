package com.example.oldmusic;

import java.util.*;

class Song {
    String title, artist, album, path, hay; long albumId; int dur, track;
    String key() { return "s" + Math.abs(path.hashCode()); }   // cover for this song only
    String akey() { return "a" + Math.abs(album.hashCode()); } // cover for the whole album
}

class Lib {
    static ArrayList<Song> all = new ArrayList<>(), queue = new ArrayList<>(), shown = new ArrayList<>(), albums = new ArrayList<>(), albumsShown = new ArrayList<>();
    static HashMap<String, Song> byPath = new HashMap<>();
    static HashMap<String, String> names = new HashMap<>(); // album renames (display only)
    static String disp(String a) { String n = names.get(a); return n == null ? a : n; }
}
