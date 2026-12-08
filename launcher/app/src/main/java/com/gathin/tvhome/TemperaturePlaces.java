package com.gathin.tvhome;

import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.content.Context;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;

/** Resolves a device fix to Android's nearest available named locality. */
final class TemperaturePlaces {
    private static final java.util.concurrent.ExecutorService IO=Executors.newSingleThreadExecutor();
    static final class Place {final String name;final double latitude,longitude;Place(String n,double a,double o){name=n;latitude=a;longitude=o;}}
    static CompletableFuture<Place> nearest(Context context,Location location){
        Location fix=new Location(location);
        return CompletableFuture.supplyAsync(()->{
            try {
                if(!Geocoder.isPresent())throw new IllegalStateException("Geocoder unavailable");
                Geocoder geocoder=new Geocoder(context.getApplicationContext(),Locale.getDefault());
                java.util.List<Address> results=geocoder.getFromLocation(fix.getLatitude(),fix.getLongitude(),5);
                if(results==null)throw new IllegalStateException("No nearby place");
                for(Address a:results){if(!a.hasLatitude()||!a.hasLongitude()||!RainSettings.coordinates(a.getLatitude(),a.getLongitude()))continue;String locality=a.getLocality();if(locality==null||locality.isBlank())locality=a.getSubAdminArea();if(locality==null||locality.isBlank())locality=a.getAdminArea();if(locality==null||locality.isBlank())continue;String country=a.getCountryName();return new Place(country==null?locality:locality+", "+country,a.getLatitude(),a.getLongitude());}
                throw new IllegalStateException("No nearby city");
            }catch(Exception e){throw new java.util.concurrent.CompletionException(e);}
        },IO);
    }
}
