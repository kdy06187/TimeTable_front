package com.example.timetable.library;

import com.example.timetable.library.LibraryException.Reason;
import com.example.timetable.library.LibraryNode.Kind;
import com.example.timetable.lms.LmsModels;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * 자료함의 폴더 나무와 모든 규칙. 바꾸는 메서드는 새 나무를 돌려주고 자기는 그대로 둔다.
 * 규칙에 어긋나면 LibraryException을 던진다.
 */
public final class LibraryTree {

    /** 파일을 보일 순서. 폴더에는 적용하지 않는다. */
    public enum Sort {
        NAME,
        /** 나중에 넣은 것부터 */
        RECENT,
        /** 큰 것부터 */
        SIZE
    }

    /** 과목이나 기타 아래에 만들 수 있는 폴더 단계. */
    static final int MAX_DEPTH = 10;
    static final String ETC_ID = "etc";
    static final String RECOVERED_FOLDER = "되찾은 파일";

    private static final String UNKNOWN_TERM = "학기 미정";

    private final Supplier<String> ids;
    private final LongSupplier clock;
    // 넣은 순서가 곧 만든 순서다. 값을 바꿔 넣어도 순서는 그대로다.
    private final Map<String, LibraryNode> nodes;
    private final Map<String, List<LibraryNode>> childrenByParent = new HashMap<>();

    private LibraryTree(Map<String, LibraryNode> nodes, Supplier<String> ids, LongSupplier clock) {
        this.nodes = nodes;
        this.ids = ids;
        this.clock = clock;
        for (LibraryNode node : nodes.values()) {
            childrenByParent.computeIfAbsent(node.parentId(), key -> new ArrayList<>()).add(node);
        }
        for (List<LibraryNode> children : childrenByParent.values()) {
            children.sort(LibraryTree::compareForDisplay);
        }
    }

    /**
     * @param ids   새 폴더와 파일에 붙일 번호. 부를 때마다 달라야 한다
     * @param clock 1970년부터 센 밀리초를 주는 시계
     */
    public static LibraryTree empty(Supplier<String> ids, LongSupplier clock) {
        return restore(Collections.emptyList(), ids, clock);
    }

    /** 저장된 항목으로 나무를 만든다. 있을 수 없는 자리에 있는 항목은 잃지 않도록 "기타"로 옮긴다. */
    static LibraryTree restore(Collection<LibraryNode> saved, Supplier<String> ids,
                               LongSupplier clock) {
        Map<String, LibraryNode> nodes = new LinkedHashMap<>();
        for (LibraryNode node : saved) nodes.put(node.id(), node);
        LibraryTree tree = new LibraryTree(nodes, ids, clock).withEtc();
        return tree.withParentsRepaired().withLoopsCut();
    }

    // ============================ 보기 ============================

    /** 저장할 순서 그대로의 모든 항목. */
    List<LibraryNode> nodes() {
        return new ArrayList<>(nodes.values());
    }

    /** 없으면 null. */
    public LibraryNode find(String nodeId) {
        return nodes.get(nodeId);
    }

    public LibraryNode etc() {
        for (LibraryNode node : nodes.values()) {
            if (node.kind() == Kind.ETC) return node;
        }
        return null;
    }

    /**
     * 바로 안에 든 것을 보일 순서로. 폴더가 먼저 온다.
     *
     * @param folderId 첫 화면이면 null
     */
    public List<LibraryNode> children(String folderId) {
        List<LibraryNode> children = childrenByParent.get(folderId);
        return children == null ? Collections.emptyList()
                : Collections.unmodifiableList(children);
    }

    /**
     * 폴더는 늘 같은 순서로 먼저 오고, 파일만 고른 순서로 늘어놓는다.
     *
     * @param folderId 첫 화면이면 null
     */
    public List<LibraryNode> children(String folderId, Sort sort) {
        List<LibraryNode> folders = new ArrayList<>();
        List<LibraryNode> files = new ArrayList<>();
        for (LibraryNode child : children(folderId)) (child.isFile() ? files : folders).add(child);
        files.sort((a, b) -> compareFiles(a, b, sort));
        folders.addAll(files);
        return folders;
    }

    /** 첫 화면 바로 아래 폴더부터 자기 자신까지. 없는 항목이면 비어 있다. */
    public List<LibraryNode> pathOf(String nodeId) {
        List<LibraryNode> path = new ArrayList<>();
        LibraryNode node = nodes.get(nodeId);
        while (node != null) {
            path.add(node);
            node = nodes.get(node.parentId());
        }
        Collections.reverse(path);
        return path;
    }

    /** 자기 자신이나 자기가 든 과목 폴더. 과목 밖에 있거나 없는 항목이면 null. */
    public LibraryNode courseOf(String nodeId) {
        for (LibraryNode node : pathOf(nodeId)) {
            if (node.kind() == Kind.COURSE) return node;
        }
        return null;
    }

    /** LMS 과목 번호로 찾은 과목 폴더. 없으면 null. */
    public LibraryNode findCourse(long lmsId) {
        for (LibraryNode node : nodes.values()) {
            if (node.kind() == Kind.COURSE && node.lmsId() == lmsId) return node;
        }
        return null;
    }

    /** 그 과제에 연결한 파일을 이름순으로. */
    public List<LibraryNode> filesForTask(long taskId) {
        List<LibraryNode> files = new ArrayList<>();
        for (LibraryNode node : nodes.values()) {
            if (node.isFile() && node.taskId() != null && node.taskId() == taskId) files.add(node);
        }
        files.sort(LibraryTree::compareForDisplay);
        return files;
    }

    /** 모든 폴더를 보이는 순서로, 위 폴더 바로 다음에 그 안의 폴더가 오게 늘어놓는다. */
    public List<LibraryNode> foldersExcept(Collection<String> excludedIds) {
        List<LibraryNode> result = new ArrayList<>();
        addFoldersInside(null, excludedIds, result);
        return result;
    }

    private void addFoldersInside(String folderId, Collection<String> excludedIds,
                                  List<LibraryNode> result) {
        for (LibraryNode child : children(folderId)) {
            if (child.isFile() || excludedIds.contains(child.id())) continue;
            result.add(child);
            addFoldersInside(child.id(), excludedIds, result);
        }
    }

    /** 고른 것과 그 안에 든 것까지 모두 몇 개인지. */
    public int countInside(Collection<String> nodeIds) {
        return withInside(nodeIds).size();
    }

    public long totalSize() {
        long total = 0;
        for (LibraryNode node : nodes.values()) {
            if (node.size() != null) total += node.size();
        }
        return total;
    }

    /** 나무에 있는 파일들의 디스크 이름. */
    Set<String> blobs() {
        Set<String> blobs = new HashSet<>();
        for (LibraryNode node : nodes.values()) {
            if (node.blob() != null) blobs.add(node.blob());
        }
        return blobs;
    }

    // ============================ 바꾸기 ============================

    public LibraryTree addFolder(String parentId, String name) {
        requireHolder(parentId);
        if (folderDepth(parentId) >= MAX_DEPTH) throw new LibraryException(Reason.TOO_DEEP);
        String checked = LibraryNames.checkTyped(name, "", LibraryNames.MAX_TYPED_LENGTH);
        requireFree(parentId, checked);
        return with(LibraryNode.folder(ids.get(), parentId, checked, clock.getAsLong()));
    }

    /** 이름이 겹치면 (2)를 붙인다. */
    public LibraryTree addFile(String parentId, NewFile file) {
        requireHolder(parentId);
        String name = LibraryNames.freeName(file.name(), namesIn(parentId));
        return with(LibraryNode.file(ids.get(), parentId, name, file, clock.getAsLong()));
    }

    /** @param name 파일이면 확장자를 뺀 부분 */
    public LibraryTree rename(String nodeId, String name) {
        LibraryNode node = requireEditable(nodeId);
        String extension = node.isFile() ? LibraryNames.extensionOf(node.name()) : "";
        // 밖에서 온 긴 이름은 조금만 고쳐도 60자가 넘을 수 있어, 지금 길이까지는 받아 준다.
        int maxLength = Math.max(LibraryNames.MAX_TYPED_LENGTH,
                node.name().length() - extension.length());
        String checked = LibraryNames.checkTyped(name, extension, maxLength);
        if (checked.equals(node.name())) return this;
        requireFree(node.parentId(), checked);
        return with(node.withName(checked));
    }

    /**
     * 파일을 과제에 연결한다. 과목 폴더 안의 파일만 된다.
     *
     * @param taskId 연결을 풀려면 null
     */
    public LibraryTree linkTask(String fileId, Long taskId) {
        LibraryNode file = require(fileId);
        if (!file.isFile() || (taskId != null && courseOf(fileId) == null)) {
            throw new LibraryException(Reason.CANNOT_LINK);
        }
        return Objects.equals(file.taskId(), taskId) ? this : with(file.withTaskId(taskId));
    }

    /**
     * 이름이 겹치면 (2)를 붙인다. 하나라도 옮길 수 없으면 아무것도 옮기지 않는다.
     * 다른 과목이나 과목 밖으로 옮긴 파일은 과제 연결이 풀린다.
     */
    public LibraryTree move(Collection<String> nodeIds, String targetId) {
        requireHolder(targetId);
        Set<String> names = namesIn(targetId);
        LibraryNode targetCourse = courseOf(targetId);
        LibraryTree result = this;
        for (LibraryNode node : outermost(nodeIds)) {
            requireEditable(node.id());
            requireMovable(node, targetId);
            if (targetId.equals(node.parentId())) continue;
            String name = freeNameOf(node, names);
            names.add(name);
            result = result.with(node.withParent(targetId).withName(name));
            boolean sameCourse = targetCourse != null
                    && isInCourse(node.id(), targetCourse.id());
            if (!sameCourse) result = result.withoutTasksInside(node.id());
        }
        return result;
    }

    private boolean isInCourse(String nodeId, String courseFolderId) {
        LibraryNode course = courseOf(nodeId);
        return course != null && course.id().equals(courseFolderId);
    }

    // 폴더를 옮기면 안에 든 파일도 다른 과목의 것이 되므로 모두 푼다.
    private LibraryTree withoutTasksInside(String nodeId) {
        Map<String, LibraryNode> next = new LinkedHashMap<>(nodes);
        boolean changed = false;
        for (String insideId : withInside(Collections.singleton(nodeId))) {
            LibraryNode node = nodes.get(insideId);
            if (node.taskId() == null) continue;
            next.put(insideId, node.withTaskId(null));
            changed = true;
        }
        return changed ? new LibraryTree(next, ids, clock) : this;
    }

    private void requireMovable(LibraryNode node, String targetId) {
        if (pathOf(targetId).contains(node)) throw new LibraryException(Reason.INTO_ITSELF);
        if (folderDepth(targetId) + folderHeight(node) > MAX_DEPTH) {
            throw new LibraryException(Reason.TOO_DEEP);
        }
    }

    /** @param confirmedCount 사용자가 확인한 countInside. 그 사이에 달라졌으면 지우지 않는다 */
    public LibraryTree delete(Collection<String> nodeIds, int confirmedCount) {
        for (String nodeId : nodeIds) requireEditable(nodeId);
        Set<String> gone = withInside(nodeIds);
        if (gone.size() != confirmedCount) throw new LibraryException(Reason.COUNT_CHANGED);
        Map<String, LibraryNode> next = new LinkedHashMap<>(nodes);
        next.keySet().removeAll(gone);
        return new LibraryTree(next, ids, clock);
    }

    /** 없는 과목 폴더를 만들고 바뀐 이름을 맞춘다. 지우지는 않으며, 달라진 것이 없으면 자기 자신이다. */
    public LibraryTree syncCourses(List<LmsModels.Course> visible) {
        LibraryTree result = this;
        for (LmsModels.Course course : visible) result = result.withCourse(course);
        return result;
    }

    private LibraryTree withCourse(LmsModels.Course course) {
        String name = orDefault(course.name(), "이름 없는 과목");
        LibraryNode folder = findCourse(course.id());
        if (folder != null) return withFixedName(folder, name).withTermName(course.term());

        LibraryTree result = withTerm(course.term());
        String termFolderId = result.findTerm(course.term().id()).id();
        return result.with(LibraryNode.course(
                ids.get(), termFolderId, course.id(), name, clock.getAsLong()));
    }

    private LibraryTree withTerm(LmsModels.Term term) {
        if (findTerm(term.id()) != null) return withTermName(term);
        String name = term.id() == null ? UNKNOWN_TERM : orDefault(term.name(), "이름 없는 학기");
        return with(LibraryNode.term(ids.get(), term.id(), name, clock.getAsLong()));
    }

    private LibraryTree withTermName(LmsModels.Term term) {
        LibraryNode folder = term.id() == null ? null : findTerm(term.id());
        return folder == null ? this : withFixedName(folder, orDefault(term.name(), folder.name()));
    }

    private LibraryTree withFixedName(LibraryNode folder, String name) {
        return folder.name().equals(name) ? this : with(folder.withName(name));
    }

    /** @param termId null이면 "학기 미정" */
    private LibraryNode findTerm(Long termId) {
        for (LibraryNode node : nodes.values()) {
            if (node.kind() != Kind.TERM) continue;
            if (termId == null ? node.termId() == null : termId.equals(node.termId())) return node;
        }
        return null;
    }

    private static String orDefault(String text, String defaultText) {
        return text == null || text.trim().isEmpty() ? defaultText : text;
    }

    // ============================ 되찾기와 바로잡기 ============================

    /** 목록이 깨져 이름을 잃은 파일을 "기타"의 "되찾은 파일" 폴더에 넣는다. */
    LibraryTree addRecovered(String blob, long size) {
        LibraryTree tree = this;
        LibraryNode folder = tree.findRecoveredFolder();
        if (folder == null) {
            folder = LibraryNode.folder(ids.get(), etc().id(),
                    LibraryNames.freeFolderName(RECOVERED_FOLDER, namesIn(etc().id())),
                    clock.getAsLong());
            tree = tree.with(folder);
        }
        String name = RECOVERED_FOLDER + LibraryNames.extensionOf(blob);
        return tree.addFile(folder.id(), new NewFile(name, blob, size));
    }

    private LibraryNode findRecoveredFolder() {
        for (LibraryNode child : children(etc().id())) {
            if (child.kind() == Kind.FOLDER && child.name().equals(RECOVERED_FOLDER)) return child;
        }
        return null;
    }

    private LibraryTree withEtc() {
        if (etc() != null) return this;
        String id = nodes.containsKey(ETC_ID) ? ids.get() : ETC_ID;
        return with(LibraryNode.etc(id, clock.getAsLong()));
    }

    private LibraryTree withParentsRepaired() {
        LibraryTree result = this;
        for (LibraryNode node : nodes.values()) {
            if (isParentAllowed(node, nodes.get(node.parentId()))) continue;
            if (node.kind() == Kind.TERM || node.kind() == Kind.ETC) {
                result = result.with(node.withParent(null));
            } else if (node.kind() == Kind.COURSE) {
                // 과목 폴더는 지울 수 없어 "기타"에 두면 계속 남는다. 학기를 모르는 과목으로 다룬다.
                result = result.withTerm(LmsModels.Term.UNKNOWN);
                result = result.with(node.withParent(result.findTerm(null).id()));
            } else {
                result = result.movedToEtc(node);
            }
        }
        return result;
    }

    private static boolean isParentAllowed(LibraryNode node, LibraryNode parent) {
        switch (node.kind()) {
            case TERM:
            case ETC:
                return node.parentId() == null;
            case COURSE:
                return parent != null && parent.kind() == Kind.TERM;
            default:
                return parent != null && parent.canHold();
        }
    }

    // 서로를 부모로 가리키는 폴더는 어느 화면에도 나오지 않고, 따라 올라가면 끝나지 않는다.
    private LibraryTree withLoopsCut() {
        LibraryTree result = this;
        for (String startId : nodes.keySet()) {
            Set<String> visited = new HashSet<>();
            LibraryNode node = result.nodes.get(startId);
            while (node != null && visited.add(node.id())) node = result.nodes.get(node.parentId());
            if (node != null) result = result.movedToEtc(node);
        }
        return result;
    }

    private LibraryTree movedToEtc(LibraryNode node) {
        String etcId = etc().id();
        String name = freeNameOf(node, namesIn(etcId));
        return with(node.withParent(etcId).withName(name)).withoutTasksInside(node.id());
    }

    // ============================ 도우미 ============================

    private static String freeNameOf(LibraryNode node, Set<String> taken) {
        return node.isFile() ? LibraryNames.freeName(node.name(), taken)
                : LibraryNames.freeFolderName(node.name(), taken);
    }

    private LibraryTree with(LibraryNode node) {
        Map<String, LibraryNode> next = new LinkedHashMap<>(nodes);
        next.put(node.id(), node);
        return new LibraryTree(next, ids, clock);
    }

    private LibraryNode require(String nodeId) {
        LibraryNode node = nodes.get(nodeId);
        if (node == null) throw new LibraryException(Reason.NOT_FOUND);
        return node;
    }

    private LibraryNode requireEditable(String nodeId) {
        LibraryNode node = require(nodeId);
        if (!node.isEditable()) throw new LibraryException(Reason.FIXED_FOLDER);
        return node;
    }

    private void requireHolder(String folderId) {
        // 첫 화면은 항목이 아니라서 번호가 없다.
        if (folderId == null || !require(folderId).canHold()) {
            throw new LibraryException(Reason.CANNOT_HOLD);
        }
    }

    private void requireFree(String parentId, String name) {
        if (namesIn(parentId).contains(name)) throw new LibraryException(Reason.NAME_TAKEN);
    }

    private Set<String> namesIn(String folderId) {
        Set<String> names = new HashSet<>();
        for (LibraryNode child : children(folderId)) names.add(child.name());
        return names;
    }

    private int folderDepth(String folderId) {
        int depth = 0;
        for (LibraryNode node : pathOf(folderId)) {
            if (node.kind() == Kind.FOLDER) depth++;
        }
        return depth;
    }

    /** 자기까지 포함해 폴더가 몇 겹인지. 파일이면 0. */
    private int folderHeight(LibraryNode node) {
        if (node.isFile()) return 0;
        int deepest = 0;
        for (LibraryNode child : children(node.id())) {
            deepest = Math.max(deepest, folderHeight(child));
        }
        return deepest + 1;
    }

    /** 함께 고른 폴더 안에 이미 든 것은 뺀다. 폴더를 따라가야 구조가 유지된다. */
    private List<LibraryNode> outermost(Collection<String> nodeIds) {
        Set<String> chosen = new LinkedHashSet<>(nodeIds);
        List<LibraryNode> result = new ArrayList<>();
        for (String nodeId : chosen) {
            LibraryNode node = require(nodeId);
            boolean insideChosen = false;
            for (LibraryNode ancestor : pathOf(node.parentId())) {
                if (chosen.contains(ancestor.id())) insideChosen = true;
            }
            if (!insideChosen) result.add(node);
        }
        return result;
    }

    private Set<String> withInside(Collection<String> nodeIds) {
        Set<String> result = new HashSet<>();
        for (String nodeId : nodeIds) {
            if (nodes.containsKey(nodeId)) addWithInside(nodeId, result);
        }
        return result;
    }

    private void addWithInside(String nodeId, Set<String> result) {
        result.add(nodeId);
        for (LibraryNode child : children(nodeId)) addWithInside(child.id(), result);
    }

    // 같은 순위에서 0이면 넣은 순서가 유지된다. 사용자 폴더는 그렇게 만든 순서로 보인다.
    private static int compareForDisplay(LibraryNode a, LibraryNode b) {
        int byGroup = Integer.compare(displayGroup(a), displayGroup(b));
        if (byGroup != 0) return byGroup;
        switch (a.kind()) {
            case TERM:
                // LMS 학기 번호는 나중에 만든 학기일수록 크다.
                return a.termId() == null ? 0 : b.termId().compareTo(a.termId());
            case COURSE:
                return LibraryNames.compareNatural(a.name(), b.name());
            case FILE:
                return compareFileNames(a.name(), b.name());
            default:
                return 0;
        }
    }

    private static int compareFiles(LibraryNode a, LibraryNode b, Sort sort) {
        int bySort = 0;
        if (sort == Sort.RECENT) bySort = Long.compare(b.addedAt(), a.addedAt());
        if (sort == Sort.SIZE) bySort = Long.compare(sizeOf(b), sizeOf(a));
        return bySort != 0 ? bySort : compareFileNames(a.name(), b.name());
    }

    // 망가진 목록에서 온 파일은 크기가 없을 수 있다.
    private static long sizeOf(LibraryNode file) {
        return file.size() == null ? 0 : file.size();
    }

    // 확장자까지 한꺼번에 비교하면 "정리 (2).pdf"가 "정리.pdf"보다 앞에 온다.
    private static int compareFileNames(String a, String b) {
        int byStem = LibraryNames.compareNatural(
                LibraryNames.withoutExtension(a), LibraryNames.withoutExtension(b));
        return byStem != 0 ? byStem : LibraryNames.compareNatural(a, b);
    }

    private static int displayGroup(LibraryNode node) {
        switch (node.kind()) {
            case TERM:
                return node.termId() == null ? 1 : 0;
            case ETC:
                return 2;
            case FILE:
                return 4;
            default:
                return 3;
        }
    }
}
