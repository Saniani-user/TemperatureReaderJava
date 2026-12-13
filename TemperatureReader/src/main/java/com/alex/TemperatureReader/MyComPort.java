package com.alex.TemperatureReader;

import java.io.IOException;
import java.util.Arrays;
import static com.alex.TemperatureReader.TemperatureReader.ESP_32_PORT;
import com.fazecast.jSerialComm.SerialPort;

public class MyComPort {
	public static void checkPortConnection(SerialPort port) throws IOException {
		if(port.bytesAvailable()==-1) {
			throw new IOException("Lost connection");
		}
	}
	
	static byte[] readPayLoad(int size) throws IOException, IllegalStateException {
		
		if(ESP_32_PORT.bytesAvailable() == -1) {
			throw new IOException("Lost connection");
		}
		return readBytesFromPort(size);
	}

	private static byte[] readBytesFromPort(int size) throws IllegalStateException, IOException {
		byte[] payload = new byte[size];
		checkIncomingData(payload);
		
		return payload;
	}
	
	private static void checkIncomingData(byte[] payload) throws IllegalStateException, IOException {
		int numRead = ESP_32_PORT.readBytes(payload, payload.length);
		if(numRead == -1) {
			throw new IOException("Lost connection");
		}
		if (numRead != payload.length) {
			throw new IllegalStateException("Data lost");
		}

		if (!checkCRC(Arrays.copyOfRange(payload, 0, payload.length-1), payload[payload.length-1])) {
			throw new IllegalStateException("Data corrupted");
		}
		
	}
	
	private static boolean checkCRC(byte[] payload, byte inCrc) {
		byte crc = TemperatureReader.getCrc(payload);
		
		if(crc == inCrc) {
			return true;
		}
		else {
			return false;
		}
	}
	
}
