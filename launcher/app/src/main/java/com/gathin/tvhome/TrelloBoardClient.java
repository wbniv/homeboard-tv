package com.gathin.tvhome;

import org.json.JSONException;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Read one board over TLS. Call off the UI thread; credentials never enter the URL or logs. */
final class TrelloBoardClient {
    static final int MAX_RESPONSE_BYTES=4*1024*1024;
    static final class Failure extends IOException {
        enum Reason { AUTHORIZATION, BOARD_NOT_FOUND, UNAVAILABLE, RATE_LIMIT, INVALID_RESPONSE }
        final Reason reason;
        Failure(Reason reason) { super(reason.name()); this.reason=reason; }
    }
    interface ConnectionFactory { HttpURLConnection open(URL url) throws IOException; }
    private final ConnectionFactory connections;
    TrelloBoardClient() { this(url -> (HttpURLConnection)url.openConnection()); }
    TrelloBoardClient(ConnectionFactory connections) { this.connections=connections; }

    TrelloBoardSnapshot fetch(String boardId, String key, String token) throws IOException {
        if (boardId==null || !boardId.matches("[A-Za-z0-9]{8}|[A-Za-z0-9]{24}") || !credential(key) || !credential(token))
            throw new IllegalArgumentException("Invalid Trello connection");
        URL url=new URL("https://api.trello.com/1/boards/"+boardId+
                "?fields=id,name&lists=all&list_fields=id,name,pos,closed&cards=open&card_fields=id,name,desc,due,idList,pos");
        HttpURLConnection connection=connections.open(url);
        try {
            connection.setConnectTimeout(10000); connection.setReadTimeout(15000);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("Accept","application/json");
            connection.setRequestProperty("Authorization","OAuth oauth_consumer_key=\""+key+"\", oauth_token=\""+token+"\"");
            int status=connection.getResponseCode();
            if (status==401 || status==403) throw new Failure(Failure.Reason.AUTHORIZATION);
            if (status==404) throw new Failure(Failure.Reason.BOARD_NOT_FOUND);
            if (status==429) throw new Failure(Failure.Reason.RATE_LIMIT);
            if (status!=200) throw new Failure(Failure.Reason.UNAVAILABLE);
            try (InputStream input=connection.getInputStream(); ByteArrayOutputStream bytes=new ByteArrayOutputStream()) {
                byte[] buffer=new byte[8192]; int read;
                while ((read=input.read(buffer))!=-1) {
                    if (bytes.size()+read>MAX_RESPONSE_BYTES) throw new Failure(Failure.Reason.INVALID_RESPONSE);
                    bytes.write(buffer,0,read);
                }
                try { return TrelloBoardSnapshot.fromTrello(new JSONObject(bytes.toString(StandardCharsets.UTF_8.name()))); }
                catch (JSONException invalid) { throw new Failure(Failure.Reason.INVALID_RESPONSE); }
            }
        } finally { connection.disconnect(); }
    }
    private static boolean credential(String value) {
        return value!=null && value.length()>=8 && value.length()<=256 && value.matches("[A-Za-z0-9_-]+");
    }
}
