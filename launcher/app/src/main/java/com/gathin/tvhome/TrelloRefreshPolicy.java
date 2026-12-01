package com.gathin.tvhome;

/** Keeps automatic refresh bounded across temporary failures and lifecycle pauses. */
final class TrelloRefreshPolicy {
    private static final long BASE=5*60*1000L, MAX=60*60*1000L;
    private int failures;
    private long next;
    void completed(boolean success,long now){
        failures=success?0:Math.min(failures+1,5);
        long delay=success?BASE:Math.min(MAX,BASE << (failures-1));
        next=now+delay;
    }
    void reset(){failures=0;next=0;}
    long remaining(long now){return Math.max(0,next-now);}
}
