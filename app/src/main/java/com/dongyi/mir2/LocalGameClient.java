package com.dongyi.mir2;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.BufferedWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

final class LocalGameClient {
    JSONObject request(String action, JSONObject data) throws Exception {
        JSONObject request = new JSONObject();
        request.put("action", action);
        request.put("data", data == null ? new JSONObject() : data);

        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress("127.0.0.1", LocalGameServerService.PORT), 1500);
            socket.setSoTimeout(3000);
            try (BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(
                    socket.getOutputStream(), StandardCharsets.UTF_8));
                 BufferedReader reader = new BufferedReader(new InputStreamReader(
                    socket.getInputStream(), StandardCharsets.UTF_8))) {
                writer.write(request.toString());
                writer.write("\n");
                writer.flush();
                String line = reader.readLine();
                if (line == null) throw new IllegalStateException("本地服务端未返回数据");
                JSONObject response = new JSONObject(line);
                if (!response.optBoolean("ok", false)) {
                    throw new IllegalStateException(response.optString("error", "本地服务端请求失败"));
                }
                return response.optJSONObject("data") == null
                        ? new JSONObject() : response.getJSONObject("data");
            }
        }
    }
}
