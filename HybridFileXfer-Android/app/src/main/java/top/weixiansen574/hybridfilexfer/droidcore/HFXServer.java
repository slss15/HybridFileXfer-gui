package top.weixiansen574.hybridfilexfer.droidcore;

import android.os.Build;
import android.os.Environment;
import android.os.RemoteException;

import java.io.File;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.ServerSocketChannel;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.LinkedBlockingDeque;

import top.weixiansen574.async.BackstageTask;
import top.weixiansen574.hybridfilexfer.NativeMemory;
import top.weixiansen574.hybridfilexfer.aidl.IIOService;
import top.weixiansen574.hybridfilexfer.core.ControllerIdentifiers;
import top.weixiansen574.hybridfilexfer.core.FileBlock;
import top.weixiansen574.hybridfilexfer.core.HFXService;
import top.weixiansen574.hybridfilexfer.core.ReadFileCall;
import top.weixiansen574.hybridfilexfer.core.ReceiveFileCall;
import top.weixiansen574.hybridfilexfer.core.SendFileCall;
import top.weixiansen574.hybridfilexfer.core.SpeedMonitorThread;
import top.weixiansen574.hybridfilexfer.core.TransferConnection;
import top.weixiansen574.hybridfilexfer.core.WriteFileCall;
import top.weixiansen574.hybridfilexfer.core.bean.Directory;
import top.weixiansen574.hybridfilexfer.core.bean.RemoteFile;
import top.weixiansen574.hybridfilexfer.core.bean.ServerNetInterface;
import top.weixiansen574.hybridfilexfer.droidcore.callback.StartServerCallback;
import top.weixiansen574.hybridfilexfer.core.callback.TransferFileCallback;
import top.weixiansen574.nio.DataByteChannel;

public class HFXServer extends HFXService {
    public static final int DISCOVERY_PORT = 5741;
    public static HFXServer instance;
    protected final IIOService ioService;
    protected ServerSocketChannel serverSocketChannel;
    protected DatagramSocket discoverySocket;
    protected DataByteChannel pcCtChannel;
    protected int remoteFileSystem;
    protected String remoteHomeDir;

    public HFXServer(IIOService ioService) {
        this.ioService = ioService;
    }

    public void startServer(int port, List<ServerNetInterface> interfaceList, int localBufferCount, int remoteBufferCount, StartServerCallback callback) throws IOException {
        ServerSocketChannel serverSocketChannel;
        try {
            serverSocketChannel = ServerSocketChannel.open().bind(new InetSocketAddress(port));
        } catch (IOException e) {
            callback.onBindFailed(port);
            return;
        }
        this.serverSocketChannel = serverSocketChannel;
        startDiscoveryResponder(port);
        callback.onStatedServer();
        //控制通道
        DataByteChannel ctChannel;
        DataByteChannel pcCtChannel;
        //传输通道
        List<TransferConnection> connections;
        //第一此accept的为控制通道
        conn:
        while (true) {
            //协议判断
            ctChannel = new DataByteChannel(serverSocketChannel.accept());
            byte[] headerBytes = HFXServer.CLIENT_HEADER.getBytes(StandardCharsets.UTF_8);
            byte[] header = new byte[headerBytes.length];
            ctChannel.readFully(header);
            if (!Arrays.equals(headerBytes, header)) {
                ctChannel.writeBytes("protocol error\n");
                ctChannel.close();
                continue;
            }
            //版本判断
            int versionCode = ctChannel.readInt();
            if (versionCode != HFXServer.VERSION_CODE) {
                //返回当前服务端版本信息
                ctChannel.writeBoolean(false);//版本未正确匹配
                ctChannel.writeInt(HFXServer.VERSION_CODE);
                ctChannel.close();
                continue;
            }
            ctChannel.writeBoolean(true);//版本正确匹配
            pcCtChannel = new DataByteChannel(serverSocketChannel.accept());
            ctChannel.writeInt(interfaceList.size());//网卡IP数量
            for (ServerNetInterface netInterface : interfaceList) {
                byte[] address = netInterface.address.getAddress();
                ctChannel.writeUTF(netInterface.name);//网卡名称
                ctChannel.writeByte(address.length);//地址长度（IPv4：4与IPv6：16）
                ctChannel.write(address);//地址
                if (netInterface.clientBindAddress == null) {
                    ctChannel.writeByte(0);//地址长度（null:0）
                } else {
                    byte[] bAddress = netInterface.clientBindAddress.getAddress();
                    ctChannel.writeByte(bAddress.length);//地址长度（IPv4：4与IPv6：16）
                    ctChannel.write(bAddress);//地址
                }
            }
            //连接传输通道
            connections = new ArrayList<>(interfaceList.size());
            for (int i = 0; i < interfaceList.size(); i++) {
                //对方连接通道是否成功
                boolean succeed = ctChannel.readBoolean();
                //对方所连接通道的名称（由控制器通道发送名称）
                String name = ctChannel.readUTF();
                if (succeed) {
                    //accept通道
                    connections.add(new TransferConnection(name, new DataByteChannel(serverSocketChannel.accept())));
                    ctChannel.writeBoolean(true);
                    callback.onAccepted(name);
                } else {
                    callback.onAcceptFailed(name);
                    // 允许跳过失败的辅助传输通道，只要最终至少一条通道可用即可继续
                    ctChannel.writeBoolean(true);
                }
            }
            if (connections.isEmpty()) {
                ctChannel.close();
                continue conn;
            }
            break;
        }
        stopDiscoveryResponder();

        LinkedBlockingDeque<ByteBuffer> buffers = this.buffers;
        //告知对方创建的缓冲区块数量
        ctChannel.writeInt(remoteBufferCount);
        if (!ctChannel.readBoolean()) {
            callback.onPcOOM();
            serverSocketChannel.close();
            return;
        }
        //创建缓冲区块
        for (int i = 0; i < localBufferCount; i++) {
            ByteBuffer buffer = NativeMemory.allocateLargeBuffer(FileBlock.BLOCK_SIZE);
            if (buffer != null) {
                buffers.add(buffer);
            } else {
                //释放缓冲区块内存
                for (ByteBuffer buff : buffers) {
                    NativeMemory.freeBuffer(buff);
                }
                buffers.clear();
                ctChannel.writeBoolean(false);
                serverSocketChannel.close();
                callback.onMeOOM(i, localBufferCount);
                return;
            }
        }
        ctChannel.writeBoolean(true);
        //读取对方文件系统信息
        this.remoteFileSystem = ctChannel.readInt();
        //读取对方设定的主目录
        this.remoteHomeDir = ctChannel.readUTF();
        this.ctChannel = ctChannel;
        this.pcCtChannel = pcCtChannel;
        this.connections = connections;
        String phoneHomeDir = Environment.getExternalStorageDirectory().getAbsolutePath();
        pcCtChannel.writeUTF(phoneHomeDir);
        startPcCommandLoop();
        callback.onConnectSuccess();
    }

    private void startPcCommandLoop() {
        Thread thread = new Thread(() -> {
            TransferFileCallback noOpCallback = new TransferFileCallback() {
                @Override public void onFileUploading(String iName, String path, long targetSize, long totalSize) {}
                @Override public void onFileDownloading(String iName, String path, long targetSize, long totalSize) {}
                @Override public void onSpeedInfo(List<top.weixiansen574.hybridfilexfer.core.bean.TrafficInfo> trafficInfoList) {}
                @Override public void onChannelComplete(String iName, long traffic, long time) {}
                @Override public void onChannelError(String iName, int errorType, String message) {}
                @Override public void onReadFileError(String message) {}
                @Override public void onWriteFileError(String message) {}
                @Override public void onComplete(boolean isUpload, long traffic, long time) {}
                @Override public void onIncomplete() {}
            };
            try {
                while (pcCtChannel != null) {
                    short id = pcCtChannel.readShort();
                    switch (id) {
                        case ControllerIdentifiers.LIST_FILES: {
                            String path = pcCtChannel.readUTF();
                            List<RemoteFile> files;
                            try {
                                files = listLocalFiles(path);
                            } catch (Exception e) {
                                files = null;
                            }
                            if (files == null) {
                                pcCtChannel.writeInt(-1);
                            } else {
                                pcCtChannel.writeInt(files.size());
                                for (RemoteFile file : files) {
                                    pcCtChannel.writeUTF(file.getName());
                                    pcCtChannel.writeUTF(file.getPath());
                                    pcCtChannel.writeLong(file.lastModified());
                                    pcCtChannel.writeLong(file.getSize());
                                    pcCtChannel.writeBoolean(file.isDirectory());
                                }
                            }
                            break;
                        }
                        case ControllerIdentifiers.DELETE_FILE: {
                            String target = pcCtChannel.readUTF();
                            boolean ok;
                            try {
                                ok = deleteLocalFile(target);
                            } catch (Exception e) {
                                ok = false;
                            }
                            pcCtChannel.writeBoolean(ok);
                            break;
                        }
                        case ControllerIdentifiers.MKDIR: {
                            String parent = pcCtChannel.readUTF();
                            String child = pcCtChannel.readUTF();
                            boolean ok;
                            try {
                                ok = createLocalDir(parent, child);
                            } catch (Exception e) {
                                ok = false;
                            }
                            pcCtChannel.writeBoolean(ok);
                            break;
                        }
                        case ControllerIdentifiers.REQUEST_RECEIVE: {
                            synchronized (transferLock) {
                                if (!receiveFiles(pcCtChannel, noOpCallback)) {
                                    return;
                                }
                            }
                            break;
                        }
                        case ControllerIdentifiers.REQUEST_SEND: {
                            int listSize = pcCtChannel.readInt();
                            List<RemoteFile> fileList = new ArrayList<>(listSize);
                            for (int i = 0; i < listSize; i++) {
                                fileList.add(new RemoteFile(new File(pcCtChannel.readUTF())));
                            }
                            Directory localDir = new Directory(pcCtChannel.readUTF(), Directory.FILE_SYSTEM_UNIX);
                            int pcFs = pcCtChannel.readInt();
                            Directory remoteDir = new Directory(pcCtChannel.readUTF(), pcFs);
                            synchronized (transferLock) {
                                if (!sendFiles(pcCtChannel, fileList, localDir, remoteDir, noOpCallback)) {
                                    return;
                                }
                            }
                            break;
                        }
                        case ControllerIdentifiers.SHUTDOWN:
                            return;
                    }
                }
            } catch (Exception ignored) {
            }
        }, "HFX-PcCommandLoop");
        thread.setDaemon(true);
        thread.start();
    }

    private void startDiscoveryResponder(int serverPort) {
        stopDiscoveryResponder();
        Thread thread = new Thread(() -> {
            try (DatagramSocket socket = new DatagramSocket(DISCOVERY_PORT)) {
                discoverySocket = socket;
                socket.setBroadcast(true);
                byte[] buf = new byte[256];
                String deviceLabel = (Build.MANUFACTURER + " " + Build.MODEL).trim();
                byte[] reply = ("HFX_SERVER|" + deviceLabel + "|" + serverPort + "|" + VERSION_CODE)
                        .getBytes(StandardCharsets.UTF_8);
                while (!socket.isClosed()) {
                    DatagramPacket packet = new DatagramPacket(buf, buf.length);
                    socket.receive(packet);
                    String msg = new String(packet.getData(), packet.getOffset(), packet.getLength(), StandardCharsets.UTF_8).trim();
                    if ("HFX_DISCOVER".equals(msg)) {
                        DatagramPacket resp = new DatagramPacket(reply, reply.length, packet.getAddress(), packet.getPort());
                        socket.send(resp);
                    }
                }
            } catch (IOException ignored) {
            } finally {
                discoverySocket = null;
            }
        }, "HFX-LanDiscovery");
        thread.setDaemon(true);
        thread.start();
    }

    private void stopDiscoveryResponder() {
        DatagramSocket socket = discoverySocket;
        if (socket != null && !socket.isClosed()) {
            socket.close();
        }
    }

    public void closeServerSocket() {
        stopDiscoveryResponder();
        if (serverSocketChannel != null) {
            try {
                serverSocketChannel.close();
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
    }

    public void disconnect(BackstageTask.BaseEventHandler callback) {
        new DisconnectTask(callback, this).execute();
    }

    public int getRemoteFileSystem() {
        return remoteFileSystem;
    }

    public String getRemoteHomeDir() {
        return remoteHomeDir;
    }

    public void sendFilesToRemote(List<RemoteFile> files, Directory localDir, Directory remoteDir, TransferFileCallback callback) throws IOException {
        synchronized (transferLock) {
            ctChannel.writeShort(ControllerIdentifiers.REQUEST_RECEIVE);//请求对方接收
            sendFiles(files, localDir, remoteDir, callback);
        }
    }

    public void sendFilesToShelf(List<RemoteFile> files, Directory localDir, Directory remoteDir, TransferFileCallback callback) throws IOException {
        synchronized (transferLock) {
            ctChannel.writeShort(ControllerIdentifiers.REQUEST_SEND);
            ctChannel.writeInt(files.size());
            for (RemoteFile file : files) {
                ctChannel.writeUTF(file.getPath());
            }
            ctChannel.writeUTF(localDir.path);
            ctChannel.writeInt(localDir.fileSystem);
            ctChannel.writeUTF(remoteDir.path);
            receiveFiles(callback);
        }
    }

    public List<RemoteFile> listLocalFiles(String path) throws RemoteException {
        return listLocalFiles(ioService, path);
    }

    public boolean deleteLocalFile(String file) throws RemoteException {
        return ioService.deleteFile(file);
    }

    public boolean createLocalDir(String parent, String child) throws RemoteException {
        return ioService.appendAndMkdirs(parent, child);
    }

    public List<RemoteFile> listClientFiles(String path) throws IOException {
        ctChannel.writeShort(ControllerIdentifiers.LIST_FILES);
        ctChannel.writeUTF(path);
        int listSize = ctChannel.readInt();
        if (listSize == -1) {
            return null;
        }
        ArrayList<RemoteFile> remoteFiles = new ArrayList<>(listSize);
        //| name       | path       | lastModified | size    | isDirectory |
        //| ---------- | ---------- | ------------ | ------- | ----------- |
        //| String:UTF | String:UTF | long:8b      | long:8b | boolean     |
        for (int i = 0; i < listSize; i++) {
            RemoteFile remoteFile = new RemoteFile(
                    ctChannel.readUTF(),//name
                    ctChannel.readUTF(),//path
                    ctChannel.readLong(),//lastModified
                    ctChannel.readLong(),//size
                    ctChannel.readBoolean()//isDirectory
            );
            remoteFiles.add(remoteFile);
        }
        return remoteFiles;
    }

    public boolean deleteRemoteFile(String file) throws IOException {
        ctChannel.writeShort(ControllerIdentifiers.DELETE_FILE);
        ctChannel.writeUTF(file);
        return ctChannel.readBoolean();
    }

    public boolean createRemoteDir(String parent, String child) throws IOException {
        ctChannel.writeShort(ControllerIdentifiers.MKDIR);
        ctChannel.writeUTF(parent);
        ctChannel.writeUTF(child);
        return ctChannel.readBoolean();
    }

    public static List<RemoteFile> listLocalFiles(IIOService ioService, String path) throws RemoteException {
        int[] chunkIds = ioService.listFiles(path);
        if (chunkIds == null) {
            return null;
        }
        ArrayList<RemoteFile> remoteFiles = new ArrayList<>();
        for (int chunkId : chunkIds) {
            remoteFiles.addAll(ioService.getAndRemoveFileListSlice(chunkId));
        }
        return remoteFiles;
    }

    public List<String> getConnectionListINames() {
        List<String> names = new ArrayList<>(connections.size());
        for (TransferConnection connection : connections) {
            names.add(connection.iName);
        }
        return names;
    }

    public void disconnect(){
        //释放缓冲区块内存
        for (ByteBuffer buffer : buffers) {
            NativeMemory.freeBuffer(buffer);
        }
        buffers.clear();
        if (serverSocketChannel != null) {
            if (ctChannel != null) {
                try {
                    //通知断开连接
                    ctChannel.writeShort(ControllerIdentifiers.SHUTDOWN);
                } catch (IOException ignored) {
                }
            }
            if (pcCtChannel != null) {
                try {
                    pcCtChannel.close();
                } catch (IOException ignored) {
                }
            }
            try {
                serverSocketChannel.close();
            } catch (IOException ignored) {
            }
        }
        //关闭所有用于传输的连接
        if (connections != null) {
            for (TransferConnection connection : connections) {
                try {
                    connection.close();
                } catch (IOException ignored) {
                }
            }
        }
    }

    public void close(){
        //释放并清理缓冲区块
        for (ByteBuffer buffer : buffers) {
            NativeMemory.freeBuffer(buffer);
        }
        buffers.clear();
        //关闭serverSocket，释放端口绑定，不用管其他accept的Socket
        if (serverSocketChannel != null) {
            try {
                serverSocketChannel.close();
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
    }

    @Override
    protected WriteFileCall createWriteFileCall(LinkedBlockingDeque<ByteBuffer> buffers, int dequeCount) {
        return new DroidWriteFileCall(buffers,dequeCount,ioService);
    }

    @Override
    protected ReadFileCall createReadFileCall(LinkedBlockingDeque<ByteBuffer> buffers, List<RemoteFile> files, Directory localDir, Directory remoteDir, int operateThreadCount) {
        return new DroidReadFileCall(ioService,buffers,files,localDir,remoteDir,operateThreadCount);
    }
}
