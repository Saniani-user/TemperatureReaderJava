package com.alex.TemperatureReader;
import com.alex.wrap.TimeAndValue;
import com.fazecast.jSerialComm.SerialPort;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class TemperatureReader {
	private static Thread PORT_FINDER_THREAD = new Thread();
	private static Thread DATA_READER_THREAD = new Thread();
	private static Thread DATA_ANALYSE_THREAD = new Thread();
	
	private static int BAUD_RATE = 9600;
	private static String DATA_FILE_PATH = "data.txt";
	static SerialPort ESP_32_PORT;
	private static byte COMMAND = 0;
	private static final byte ESP32_PRINT_DATA = 0x01;
	
	private static boolean IS_CLOSE_APP = false;
	private static boolean IS_STOP_READING = false;
	private static boolean IS_STOP_ANALYSE = false;
	
	private static boolean IS_ALIVE_FIND_THREAD = false;
	private static boolean IS_ALIVE_READING_THREAD = false;
	private static boolean IS_ALIVE_ANALISNG_THREAD = false;
	
	private static final String FIND_PORT_COMMAND = "find_port";
	private static final String FP_COMMAND = "fp";
	private static final String E_COMMAND = "e";
	private static final String EXIT_COMMAND = "exit";
	private static final String CLOSE_COMMAND = "close";
	private static final String RD_COMMAND = "rd";
	private static final String READ_DATA_COMMAND = "read_data";
	private static final String SR_COMMAND = "sr";
	private static final String A_COMMAND = "a";
	private static final String ANALYSE_COMMAND = "analyse";
	private static final String SA_COMMAND = "sa";
	
	private static final DateTimeFormatter FORMATTER = 
	        DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm:ss");
	
	class PortFinder{
		private static void findPort() {
			resetPort();
			SerialPort ports[] = SerialPort.getCommPorts();
			
			for(SerialPort port : ports) {
				if(IS_CLOSE_APP) {
					return;
				}
				
				port.setBaudRate(BAUD_RATE);
				port.setComPortTimeouts(SerialPort.TIMEOUT_READ_BLOCKING, 6000, 0);
				
				if(openPort(port)) {			
					break;
				}
				port.closePort();				
			}
			printResults();
			IS_ALIVE_FIND_THREAD = false;
		}

		private static boolean openPort(SerialPort port) {
			if(port.openPort()) {
				try {
					if(exchangeMessage(port)) {
						ESP_32_PORT = port;						
						return true;
					}
					
				} catch(Exception e) {
					
				}
			}
			return false;
		}
		
		private static void resetPort() {	
			if(ESP_32_PORT != null) {
				ESP_32_PORT.closePort();
				ESP_32_PORT = null;
			}
		}

		private static boolean exchangeMessage(SerialPort port) throws IOException {
			int b = port.bytesAvailable();
			port.readBytes(new byte[b], b);
			sendWhoAreYouMSG(port);
			return recieveMessage(port);
			
		}

		private static void sendWhoAreYouMSG(SerialPort port) {
			ByteBuffer buffer = ByteBuffer.allocate(4);
			// 2. Указываем порядок байтов (для ESP32 обычно используется LITTLE_ENDIAN)
			buffer.order(ByteOrder.LITTLE_ENDIAN);
			buffer.put((byte)0x40);
			buffer.put((byte)0x50);
			buffer.put((byte)0x11);
			byte[] packet = buffer.array();
			packet[3] = TemperatureReader.getCrc(packet, (byte)0x11);			
			port.writeBytes(packet, packet.length);
		}
		
		

		private static boolean recieveMessage(SerialPort port) throws IOException {
			MyComPort.checkPortConnection(port);
			if(!checkHeaders(port)){
				return false;
			}
			
			return true;
		}
		
		private static boolean checkHeaders(SerialPort port) {			
			long deadline = System.currentTimeMillis() + 1200;
			while(!IS_CLOSE_APP && System.currentTimeMillis()<deadline) {
				if(compareHeaders(port)) {
					return true;
				}				
				try {
					Thread.sleep(1);
				} catch (InterruptedException e) {
					IS_CLOSE_APP = true;
					return false;					
				}
			}
			
			return false;
		}

		private static boolean compareHeaders(SerialPort port) {
			byte[] header = {0};
			if (port.readBytes(header, 1) == 1 && header[0] == 0x40) {
				if (port.readBytes(header, 1) == 1 && header[0] == 0x50) {
					return checkCommand(port, header);
				}
			}
			return false;
		}

		private static boolean checkCommand(SerialPort port, byte[] command) {
			if(port.readBytes(command, 1) == 1 && command[0] == 0x11) {
				if(port.readBytes(command, 1) == 1) {
					byte crc = TemperatureReader.getCrc(null, (byte)0x11);
					if (crc == command[0]) {
						return true;
					}
				}
			}
			return false;
		}
		
		private static void printResults() {
			if(ESP_32_PORT==null) {
				System.out.println("Devices not found");
			}
			else {
				System.out.println("finded port " + ESP_32_PORT.getSystemPortName());
			}
		}
	}
	
	class InputCommands{
		static Scanner input = new Scanner(System.in);
		
		private static void readCommands() {
			printCommandList();
			while(!IS_CLOSE_APP) {
				String command = input.nextLine();
				checkCommand(command.toLowerCase());
			}
		}
		
		public static void printCommandList() {
			String commandList = """
					Commands:
					find_port, fp   - find device;
					read_data, rd   - read data from device;
					sr              - stop reading data;
					e, exit, close  - close application;
					a, analyse      - analyse readed data;
					sa              - stop analyse;
					""";
			System.out.println(commandList);
		}
		
		private static void checkCommand(String command) {
			switch(command) {
			case FP_COMMAND:{
				
			}
			case FIND_PORT_COMMAND:{
				startFindPortThread();
				break;
			}
			case E_COMMAND:{
				
			}
			case EXIT_COMMAND:{
				
			}
			case CLOSE_COMMAND:{
				stopApp();
				break;
			}
			case RD_COMMAND:{
				
			}
			case READ_DATA_COMMAND:{
				startDataReaderThread();
				break;
			}
			case SR_COMMAND:{
				IS_STOP_READING = true;
				break;
			}
			case ANALYSE_COMMAND:{
				
			}
			case A_COMMAND:{
				startAnalyseThread();
				break;
				
			}
			case SA_COMMAND:{
				IS_STOP_ANALYSE = true;
			}
			default: System.out.println("Unknown command");
			}
		}
		
		public static void stopApp() {
			IS_CLOSE_APP = true;
			if(ESP_32_PORT!=null) {
				ESP_32_PORT.closePort();
			}
		}
		
	}
	
	class DataReader{
		private static void readData() {
			
			while(!IS_CLOSE_APP||!IS_STOP_READING) {
				try {
					readBytes();
				} catch (IllegalStateException e) {

				} catch (IOException e) {
					PortFinder.resetPort();
					System.out.println(e.getMessage());
					break;
				}			
			}			
		}
		
		private static void readBytes() throws IOException {
			if(ESP_32_PORT.bytesAvailable()==-1) throw new IOException("Lost connection");
						
			byte[] headerByte = new byte[1];
			if(ESP_32_PORT.readBytes(headerByte, 1) == 1 && headerByte[0] == 0x40) {
				if(ESP_32_PORT.readBytes(headerByte, 1) == 1 && headerByte[0] == 0x50) {
					readCommand(headerByte);
				}
			}
		}
		
		private static void readCommand(byte[] commandArray) throws IOException, IllegalStateException {
			if(ESP_32_PORT.readBytes(commandArray, 1) == 1) {
				COMMAND = commandArray[0];
				runCommand(COMMAND);
			}
		}
		
		private static void runCommand(byte command) throws IllegalStateException, IOException {
			switch (command) {
			case (ESP32_PRINT_DATA): {
				WriteDataFromSHT31.writeDataSHT31();
			}
			};
			
		}
		
		class WriteDataFromSHT31 {
			private static void writeDataSHT31() throws IllegalStateException, IOException {
				byte[] payload = MyComPort.readPayLoad(4 + 1);

				String dataLine = prepareAndParseData(payload);
				writeDataLine(dataLine);
			}
			
			private static String prepareAndParseData(byte[] payload) {
				ByteBuffer data = ByteBuffer.wrap(payload);
				data.order(ByteOrder.LITTLE_ENDIAN);
				return parsetData(data);			
			}
			
			private static String parsetData(ByteBuffer data) {
				double temperature = data.getShort() / 100.0;
				double humidity = data.getShort() / 100.0;
				
				StringBuilder sb = new StringBuilder();
				sb.append("Temperature\t")
				.append(formatDouble(temperature))
				.append("\t")
				.append("Humidity\t")
				.append(formatDouble(humidity));
				
				return sb.toString();
			}
			
			private static double formatDouble(double val) {
				if(val>999.0) {
					return Double.NaN;
				}
				else {
					return val;
				}
			}		
			
			private static void writeDataLine(String line) {
				if(line.isBlank()) {
					return;
				}
				try {
					line = LocalDateTime.now().format(FORMATTER) + "\t" + line;
					System.out.println("Write in file " + line);				
					Files.writeString(Path.of(DATA_FILE_PATH), line, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
				} catch (IOException e) {				
					e.printStackTrace();
				}
			}
			
		}		
	}
	
	class DataAnalyser {
		private static List<String> READED_LINES = new ArrayList<String>();
		private static ArrayList<TimeAndValue> TEMPERATURE = new ArrayList<TimeAndValue>();
		private static ArrayList<TimeAndValue> HUMIDITY = new ArrayList<TimeAndValue>();

		private static String ANALYS_FILE = "Data.analys";
		private static Pattern TEMPERATURE_EXTRACTOR = Pattern.compile("Temperature\t(-?\\d+(?:\\.\\d+)?)\\t");
		private static Pattern HUMIDITY_EXTRACTOR = Pattern.compile("Humidity\t(\\d+(?:\\.\\d+)?)");
		private static Pattern TIME_EXTRACTOR = Pattern.compile("(\\d{2}-\\d{2}-\\d{4}\\s+\\d{2}:\\d{2}:\\d{2})\\t");
		
		private static String REPORT_FILE = "Report.txt";
		private static void analyse() {
			try {
				DataPrepare.prepareData();
				ReportMaker.clearReportFile();
				MinMax.analyseMinMax();		
				Average.analyseAverage(TEMPERATURE, "Temperature");
			} catch (IllegalArgumentException e) {
				System.out.println(e.getMessage());
				return;
			}
			catch (IOException e) {
				e.printStackTrace();
				return;
			}

		}

		private static String parseDoubleToString(double value) {
			String stringValue = String.valueOf(value);
			stringValue = stringValue.replace(".", ",");
			return stringValue;
		}

		class DataPrepare {
			private static void prepareData() throws IOException {
				copyDataFile();
				readAllLines();
				removeIncomingDataFile();
				processReadedLines();
				System.out.println("Data analys: readed lines " + TEMPERATURE.size());
				if (TEMPERATURE.size() > 0) {
					System.out.println("Data analys: first line " + TEMPERATURE.getFirst().getTime() + " last line " + TEMPERATURE.getLast().getTime() + "\n");
				}
			}

			private static void copyDataFile() throws IOException {
				Files.copy(Path.of(DATA_FILE_PATH), Path.of(ANALYS_FILE), StandardCopyOption.REPLACE_EXISTING);
			}

			private static void readAllLines() throws IOException {
				byte[] bytes = Files.readAllBytes(Path.of(ANALYS_FILE));
				if (bytes.length == 0) {
					throw new IOException("Data file is empty");
				}

				String content = new String(bytes, StandardCharsets.UTF_8);
				boolean endsWithNewLine = content.endsWith("\n");

				makeReadedLines(content, endsWithNewLine);
			}

			private static void makeReadedLines(String content, boolean endsWithNewLine) throws IOException {
				READED_LINES = content.lines().toList();
				if (!endsWithNewLine) {
					READED_LINES.remove(READED_LINES.size() - 1);
				}
				if (READED_LINES.size() == 0) {
					throw new IOException("Data file is empty");
				}
			}

			private static String TIME = "";

			private static void processReadedLines() {
				TEMPERATURE.clear();
				HUMIDITY.clear();

				for (String line : READED_LINES) {
					if (IS_CLOSE_APP || IS_STOP_ANALYSE)
						break;
					setTime(line);
					extractData(line, TEMPERATURE_EXTRACTOR, TEMPERATURE);
					extractData(line, HUMIDITY_EXTRACTOR, HUMIDITY);
				}
			}

			private static void setTime(String line) {
				Matcher matcher = TIME_EXTRACTOR.matcher(line);
				TIME = findTime(matcher);
			}

			private static String findTime(Matcher matcher) {
				if (matcher.find()) {
					return matcher.group(1);
				} else {
					return "";
				}
			}

			private static void extractData(String line, Pattern exctractor, List<TimeAndValue> dataList) {
				Matcher matcher = exctractor.matcher(line);
				Double value = getValue(matcher);
				if (value.isNaN()) {
					return;
				} else {
					TimeAndValue data = new TimeAndValue(TIME, value);
					dataList.add(data);
				}
			}

			private static Double getValue(Matcher matcher) {
				if (matcher.find()) {
					String textValue = matcher.group(1);
					return parseValue(textValue);
				} else {
					return Double.NaN;
				}
			}

			private static Double parseValue(String textValue) {
				try {
					return Double.parseDouble(textValue);
				} catch (Exception e) {
					return Double.NaN;
				}
			}
			
			private static void removeIncomingDataFile() {
				Path incomingData = Path.of(ANALYS_FILE);
				if(incomingData.toFile().exists()&&incomingData.toFile().isFile()) {
					try {
						Files.delete(incomingData);
					} catch (IOException e) {
						System.out.println("Error deleting copy of incoming data file");
						e.printStackTrace();
					}
				}
			}
		}

		class MinMax {
			private static void analyseMinMax() {
				if(TEMPERATURE.size() != 0) {
					analyseTemperature();
				}
				
			}

			private static void analyseTemperature() {
				double minTemp = getMin(TEMPERATURE);
				double maxTemp = getMax(TEMPERATURE);
				List<TimeAndValue> allMinTemp = getAllValues(minTemp, TEMPERATURE);
				List<TimeAndValue> allMaxTemp = getAllValues(maxTemp, TEMPERATURE);
				ReportMaker.writeListToReportFile(allMinTemp, "Min temperature");
				ReportMaker.writeListToReportFile(allMaxTemp, "Max temperature");
			}

			private static double getMin(List<TimeAndValue> dataList) {
				double min = Double.MAX_VALUE;
				for (TimeAndValue data : dataList) {
					if (data.getValue() < min) {
						min = data.getValue();
					}
				}
				return min;
			}

			private static double getMax(List<TimeAndValue> dataList) {
				double max = Double.MIN_VALUE;
				for (TimeAndValue data : dataList) {
					if (data.getValue() > max) {
						max = data.getValue();
					}
				}
				return max;
			}
			
			private static List<TimeAndValue> getAllValues(double value, List<TimeAndValue> dataList){
				List<TimeAndValue> result = new ArrayList<TimeAndValue>();
				for(TimeAndValue data : dataList) {
					if(data.getValue()== value) {
						result.add(data);
					}
				}
				return result;
			}

		}
		class Average{
			private final static int GROUP_SIZE = 360;
			private static List<TimeAndValue> CURRENT_GROUP = new ArrayList<TimeAndValue>();
			
			private static void analyseAverage(List<TimeAndValue> dataList, String dataType) throws IllegalArgumentException{
				fillCurrentGroup(dataList);
				calculateGroupsAverage(dataType);
			}
			
			private static void fillCurrentGroup(List<TimeAndValue> dataList) throws IllegalArgumentException{
				if(dataList.size()<GROUP_SIZE) {
					throw new IllegalArgumentException("Data list size is to small for average calculation");
				}
				int rest = dataList.size()%GROUP_SIZE;
				CURRENT_GROUP = dataList.subList(rest, dataList.size());
			}
						
			private static void calculateGroupsAverage(String dataType) {
				StringBuilder sb = new StringBuilder();
				sb.append(dataType).append(" average:\n");				
				splitByGroups(sb);
				ReportMaker.writeStringToReportFile(sb.toString());
			}

			private static void splitByGroups(StringBuilder sb) {
				int groupCount = CURRENT_GROUP.size()/GROUP_SIZE;
				for(int i = 1; i<groupCount+1; i++) {
					int startIndex = i*GROUP_SIZE - GROUP_SIZE;
					int endIndex = i*GROUP_SIZE;
					double value = calculateAverage(startIndex, endIndex);
					buildStringLine(sb, startIndex, endIndex, parseDoubleToString(value));				
				}
			}

			private static double calculateAverage(int startIndex, int endIndex) {
				double sum = 0;
				for(int i = startIndex; i<endIndex; i++) {
					sum += CURRENT_GROUP.get(i).getValue();
				}
				return Math.round(sum * 100 / GROUP_SIZE) / 100.0;
			}

			private static void buildStringLine(StringBuilder sb, int startIndex, int endIndex, String value) {
				String startTime = CURRENT_GROUP.get(startIndex).getTime();
				String endTime = CURRENT_GROUP.get(endIndex - 1).getTime();
				sb.append("from ")
				.append(startTime)
				.append(" to ")
				.append(endTime)
				.append("\t")
				.append("equals")
				.append("\t")
				.append(value)
				.append("\n");
			}
		}
		
		class ReportMaker{
			private static void clearReportFile() throws IOException{
				Files.writeString(Path.of(REPORT_FILE), "", StandardOpenOption.CREATE,
						StandardOpenOption.TRUNCATE_EXISTING);
			}
			
			private static void writeListToReportFile(List<TimeAndValue> dataList, String dataType){
				StringBuilder sb = new StringBuilder();
				sb.append(dataType).append(":\n");
				for(TimeAndValue data : dataList) {
					sb.append(data.getTime()).append("\t").append(parseDoubleToString(data.getValue())).append("\n");
				}
				try {
					Files.writeString(Path.of(REPORT_FILE), sb.toString(), StandardOpenOption.CREATE, StandardOpenOption.APPEND);
				} catch (IOException e) {
					System.out.println("Error writing to report file");
					e.printStackTrace();
				}				
			}
			
			private static void writeStringToReportFile(String text) {
				try {
					Files.writeString(Path.of(REPORT_FILE), text, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
				} catch (IOException e) {
					System.out.println("Error writing to report file");
					e.printStackTrace();
				}
			}
		}
	}

	public static void main(String[] args) {
		InputCommands.readCommands();		
	}
	
	private static void startFindPortThread() {
		synchronized (E_COMMAND) {
			if (IS_ALIVE_FIND_THREAD || IS_ALIVE_READING_THREAD) {
				return;
			}

			PORT_FINDER_THREAD = new Thread(() -> {
				System.out.println("Searching ports...");
				PortFinder.findPort();

			}, "Port finder");
			IS_ALIVE_FIND_THREAD = true;
			PORT_FINDER_THREAD.start();
		}		
	}
	
	private static void startDataReaderThread() {
		synchronized (E_COMMAND) {
			if(checkupDataReaderThread()) {
				return;
			}
			IS_STOP_READING = false;
			DATA_READER_THREAD = new Thread(() -> {
				System.out.println("Reading data...");
				DataReader.readData();	
				PortFinder.resetPort();
			}, "Data reader");
			IS_ALIVE_READING_THREAD = true;
			DATA_READER_THREAD.start();
		}
		
	}
	
	private static boolean checkupDataReaderThread() {
		if (IS_ALIVE_FIND_THREAD || IS_ALIVE_READING_THREAD) {
			return true;
		}
		
		if(ESP_32_PORT==null) {
			System.out.println("No ports found");
			return true ;
		}
		return false;
	}
	
	private static void startAnalyseThread() {
		synchronized(E_COMMAND) {
			if(IS_ALIVE_ANALISNG_THREAD) {
				return;
			}
			IS_STOP_ANALYSE = false;
			DATA_ANALYSE_THREAD = new Thread(()->{
				try {
					System.out.println("Start analysing data...\n");
					DataAnalyser.analyse();
					System.out.println("Data analys: data processed. See results in " + new File(DataAnalyser.REPORT_FILE).getAbsolutePath() + "\n");
				} catch(Exception e) {
					e.printStackTrace();
				}
				
				IS_ALIVE_ANALISNG_THREAD = false;
			}, "Analyse thread");
			
			IS_ALIVE_ANALISNG_THREAD = true;
			DATA_ANALYSE_THREAD.start();
		}
	}
	
	private static byte getCrc(byte[] pack, byte command) {
		int crc = 0x00;
		crc ^=command;
		crc = shiftCrc(crc);
		if(pack == null) return (byte)crc;
		
		crc = makePackCrc(pack, crc);
		return (byte)crc;
	}

	static byte getCrc(byte[] pack) {
		int crc = 0x00;
		crc ^=COMMAND;
		crc = shiftCrc(crc);
		
		crc = makePackCrc(pack, crc);
		return (byte)crc;
	}

	private static int makePackCrc(byte[] pack, int crc) {
		for(int i = 0; i < pack.length; i++) {
			crc ^= pack[i];
			crc = shiftCrc(crc);
		}
		return crc;
	}

	private static int shiftCrc(int crc) {
		for (int bit = 0; bit <8; bit++) {
			if((crc & 0x80) != 0) {
				crc = (crc<<1) ^ 0x07;
			}
			else {
				crc <<= 1;
			}
		}
		return crc;
	}
}
