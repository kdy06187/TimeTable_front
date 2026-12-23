package com.example.timetable.library;

import com.example.timetable.library.LibraryNode.Kind;
import com.example.timetable.library.LibraryState.Phase;
import com.example.timetable.library.LibraryState.Report;
import com.google.gson.Gson;
import com.google.gson.JsonObject;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * 목록 파일을 읽고 쓰며, 처음 읽을 때 실제 파일과 어긋난 것을 바로잡는다.
 * 스스로 잠그지 않으므로 넣기 기록(import.json)을 뺀 나머지는 한 스레드에서만 부른다.
 */
public final class LibraryStore {

    static final int VERSION = 1;
    static final String BLOB_FOLDER = "blobs";
    static final String TEMP_FOLDER = "tmp";

    private enum Reading { MISSING, OK, BROKEN, NEWER_VERSION }

    private final File listFile;
    private final File backupFile;
    private final File brokenFile;
    private final File importFile;
    private final File blobFolder;
    private final File tempFolder;
    private final LibraryDisk disk;
    private final Supplier<String> ids;
    private final LongSupplier clock;
    private final Gson gson = new Gson();
    // 정상으로 읽혔거나 저장에 성공한 지금 목록. 다음 저장 때 .bak이 된다.
    // null이면 지금 목록을 믿을 수 없다는 뜻이라 .bak을 덮어쓰지 않는다.
    private byte[] trustedContent;

    public LibraryStore(File folder, LibraryDisk disk, Supplier<String> ids, LongSupplier clock) {
        this.listFile = new File(folder, "library.json");
        this.backupFile = new File(folder, "library.json.bak");
        this.brokenFile = new File(folder, "library.json.broken");
        this.importFile = new File(folder, "import.json");
        this.blobFolder = new File(folder, BLOB_FOLDER);
        this.tempFolder = new File(folder, TEMP_FOLDER);
        this.disk = disk;
        this.ids = ids;
        this.clock = clock;
    }

    // ============================ 처음 읽기 ============================

    /** 넣기나 바꾸기를 시작하기 전에만 부른다. 그 뒤에 부르면 넣는 중인 파일을 지울 수 있다. */
    LibraryState load() {
        try {
            return judge();
        } catch (IOException | RuntimeException e) {
            trustedContent = null;
            return LibraryState.withoutTree(Phase.READ_ERROR);
        }
    }

    // 읽을 것을 모두 읽어 판단한 뒤에만 쓰거나 지운다. 읽기 오류를 깨진 것으로 착각하지 않기 위해서다.
    private LibraryState judge() throws IOException {
        ListContent current = readList(listFile);
        if (current.reading == Reading.NEWER_VERSION) {
            return LibraryState.withoutTree(Phase.NEWER_VERSION);
        }
        List<File> blobs = disk.list(blobFolder);
        if (current.reading == Reading.OK) return openNormal(current, blobs);

        ListContent backup = readList(backupFile);
        if (backup.reading == Reading.NEWER_VERSION) {
            return LibraryState.withoutTree(Phase.NEWER_VERSION);
        }
        boolean nothingSaved = current.reading == Reading.MISSING
                && backup.reading == Reading.MISSING && blobs.isEmpty();
        if (nothingSaved) return finish(LibraryTree.empty(ids, clock), false, false, 0);
        return recover(current, backup, blobs);
    }

    private LibraryState openNormal(ListContent current, List<File> blobs) {
        trustedContent = current.content;
        LibraryTree tree = LibraryTree.restore(current.nodes, ids, clock);
        Set<String> listed = tree.blobs();
        for (File blob : blobs) {
            if (!listed.contains(blob.getName())) disk.delete(blob);
        }
        if (!tree.nodes().equals(current.nodes)) saveIfPossible(tree);
        return finish(tree, false, false, 0);
    }

    // 바로잡은 것은 다음에 켤 때 똑같이 다시 할 수 있어, 저장하지 못해도 자료함은 보여 준다.
    private void saveIfPossible(LibraryTree tree) {
        try {
            save(tree);
        } catch (IOException e) {
            // 다음 저장 때 함께 저장된다.
        }
    }

    private LibraryState recover(ListContent current, ListContent backup, List<File> blobs)
            throws IOException {
        if (current.reading == Reading.BROKEN && !disk.rename(listFile, brokenFile)) {
            throw new IOException("깨진 목록을 옮기지 못했습니다");
        }
        LibraryTree tree = LibraryTree.restore(backup.nodes, ids, clock);
        Set<String> listed = tree.blobs();
        int recovered = 0;
        for (File blob : blobs) {
            if (listed.contains(blob.getName())) continue;
            File usable = withUsableName(blob);
            tree = tree.addRecovered(usable.getName(), disk.length(usable));
            recovered++;
        }
        trustedContent = null;
        save(tree);
        return finish(tree, true, backup.reading == Reading.OK, recovered);
    }

    // 앱이 만들지 않은 이름은 다음에 읽을 때 경로로 인정되지 않으므로 새 이름으로 바꾼다.
    private File withUsableName(File blob) throws IOException {
        if (LibraryNames.isDiskName(blob.getName())) return blob;
        File renamed = new File(blobFolder, LibraryNames.diskName(ids.get(), blob.getName()));
        if (!disk.rename(blob, renamed)) throw new IOException("파일을 되찾지 못했습니다");
        return renamed;
    }

    private LibraryState finish(LibraryTree tree, boolean listWasBroken,
                                boolean restoredFromBackup, int recovered) {
        clearTempFolder();
        ImportJson cut = takeCutImport();
        Report report = new Report(
                listWasBroken, restoredFromBackup, recovered, cut.total, cut.done);
        return LibraryState.ready(tree, damagedIds(tree), report);
    }

    private void clearTempFolder() {
        try {
            for (File file : disk.list(tempFolder)) disk.delete(file);
        } catch (IOException e) {
            // 자리만 차지할 뿐이라 다음에 켤 때 다시 비운다.
        }
    }

    private Set<String> damagedIds(LibraryTree tree) {
        Set<String> damaged = new HashSet<>();
        for (LibraryNode node : tree.nodes()) {
            if (node.isFile() && !hasWholeContent(node)) damaged.add(node.id());
        }
        return damaged;
    }

    /** 내용이 있고 크기가 목록과 같은지. 지금 디스크를 본다. */
    boolean hasWholeContent(LibraryNode node) {
        File file = fileOf(node);
        return file != null && node.size() != null
                && disk.exists(file) && disk.length(file) == node.size();
    }

    /** 폴더이거나, 목록에 적힌 디스크 이름을 믿을 수 없으면 null. */
    File fileOf(LibraryNode node) {
        return LibraryNames.isDiskName(node.blob()) ? new File(blobFolder, node.blob()) : null;
    }

    // ============================ 저장 ============================

    /** 실패하면 디스크의 목록은 저장하기 전 그대로다. */
    void save(LibraryTree tree) throws IOException {
        byte[] content = gson.toJson(LibraryJson.of(tree)).getBytes(StandardCharsets.UTF_8);
        File temp = tempOf(listFile);
        try {
            disk.write(temp, content);
            if (trustedContent != null) replace(backupFile, trustedContent);
            if (!disk.rename(temp, listFile)) throw new IOException("목록을 바꾸지 못했습니다");
        } catch (IOException | RuntimeException e) {
            disk.delete(temp);
            throw e;
        }
        trustedContent = content;
    }

    private void replace(File target, byte[] content) throws IOException {
        File temp = tempOf(target);
        try {
            disk.write(temp, content);
            if (!disk.rename(temp, target)) throw new IOException("파일을 바꾸지 못했습니다");
        } catch (IOException | RuntimeException e) {
            disk.delete(temp);
            throw e;
        }
    }

    private static File tempOf(File target) {
        return new File(target.getPath() + ".tmp");
    }

    /** 목록 저장이 끝난 뒤에만 부른다. 지우지 못한 파일은 다음에 켤 때 지워진다. */
    void deleteBlobs(Set<String> blobs) {
        for (String blob : blobs) {
            if (LibraryNames.isDiskName(blob)) disk.delete(new File(blobFolder, blob));
        }
    }

    // ============================ 넣기 기록 ============================

    /** 도중에 꺼졌을 때 몇 개를 넣었는지 알려 주려고 적어 둔다. 적지 못해도 넣기는 계속한다. */
    void saveImportProgress(int total, int done) {
        ImportJson json = new ImportJson();
        json.total = total;
        json.done = done;
        try {
            replace(importFile, gson.toJson(json).getBytes(StandardCharsets.UTF_8));
        } catch (IOException | RuntimeException e) {
            // 안내만 못 할 뿐 파일을 잃지는 않는다.
        }
    }

    void clearImportProgress() {
        disk.delete(importFile);
    }

    private ImportJson takeCutImport() {
        ImportJson json = null;
        try {
            if (disk.exists(importFile)) {
                json = gson.fromJson(textOf(disk.read(importFile)), ImportJson.class);
            }
        } catch (IOException | RuntimeException e) {
            // 읽지 못한 기록은 안내 없이 지운다.
        }
        clearImportProgress();
        return json == null ? new ImportJson() : json;
    }

    // ============================ 파일 형식 ============================

    private ListContent readList(File file) throws IOException {
        if (!disk.exists(file)) return new ListContent(Reading.MISSING, null, new ArrayList<>());
        byte[] content = disk.read(file);
        try {
            return parse(content);
        } catch (RuntimeException e) {
            return new ListContent(Reading.BROKEN, content, new ArrayList<>());
        }
    }

    private ListContent parse(byte[] content) {
        JsonObject json = gson.fromJson(textOf(content), JsonObject.class);
        // 새 버전은 항목의 모양이 다를 수 있어 버전부터 본다.
        int version = json.get("version").getAsInt();
        if (version > VERSION) {
            return new ListContent(Reading.NEWER_VERSION, content, new ArrayList<>());
        }
        if (version != VERSION) throw new IllegalStateException("모르는 버전입니다");
        return new ListContent(Reading.OK, content, gson.fromJson(json, LibraryJson.class).toNodes());
    }

    private static String textOf(byte[] content) {
        return new String(content, StandardCharsets.UTF_8);
    }

    private static final class ListContent {
        final Reading reading;
        final byte[] content;
        final List<LibraryNode> nodes;

        ListContent(Reading reading, byte[] content, List<LibraryNode> nodes) {
            this.reading = reading;
            this.content = content;
            this.nodes = nodes;
        }
    }

    private static final class ImportJson {
        int total;
        int done;
    }

    private static final class LibraryJson {
        int version;
        List<NodeJson> nodes;

        static LibraryJson of(LibraryTree tree) {
            LibraryJson json = new LibraryJson();
            json.version = VERSION;
            json.nodes = new ArrayList<>();
            for (LibraryNode node : tree.nodes()) json.nodes.add(NodeJson.of(node));
            return json;
        }

        /** 꼭 있어야 할 값이 빠졌으면 예외를 던져 깨진 목록으로 다루게 한다. */
        List<LibraryNode> toNodes() {
            List<LibraryNode> result = new ArrayList<>();
            Set<String> usedIds = new HashSet<>();
            int etcCount = 0;
            for (NodeJson json : nodes) {
                if (!json.isComplete() || !usedIds.add(json.id)) {
                    throw new IllegalStateException("항목이 온전하지 않습니다");
                }
                if (json.kind == Kind.ETC) etcCount++;
                result.add(json.toNode());
            }
            if (etcCount > 1) throw new IllegalStateException("기타 폴더가 여러 개입니다");
            return result;
        }
    }

    private static final class NodeJson {
        String id;
        String parentId;
        Kind kind;
        String name;
        Long lmsId;
        Long termId;
        String blob;
        Long size;
        Long addedAt;
        Long taskId;

        static NodeJson of(LibraryNode node) {
            NodeJson json = new NodeJson();
            json.id = node.id();
            json.parentId = node.parentId();
            json.kind = node.kind();
            json.name = node.name();
            json.lmsId = node.lmsId();
            json.termId = node.termId();
            json.blob = node.blob();
            json.size = node.size();
            json.addedAt = node.addedAt();
            json.taskId = node.taskId();
            return json;
        }

        // 파일의 blob이나 size가 빠진 것은 그 파일만 손상된 것으로 다룬다.
        boolean isComplete() {
            return id != null && kind != null && name != null && addedAt != null
                    && (kind != Kind.COURSE || lmsId != null);
        }

        LibraryNode toNode() {
            return new LibraryNode(id, parentId, kind, name, lmsId, termId, blob, size, addedAt,
                    taskId);
        }
    }
}
