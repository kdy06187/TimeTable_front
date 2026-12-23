package com.example.timetable.lms;

import java.util.ArrayList;
import java.util.List;

/** modules.json의 모양. 빠진 값을 0으로 착각하지 않도록 null이 될 수 있는 타입으로 읽는다. */
final class ModulesJson {

    private static final int VERSION = 1;

    Integer version;
    List<CourseJson> courses;

    static ModulesJson of(List<LmsModels.CourseModules> courses) {
        ModulesJson json = new ModulesJson();
        json.version = VERSION;
        json.courses = new ArrayList<>();
        for (LmsModels.CourseModules course : courses) json.courses.add(CourseJson.of(course));
        return json;
    }

    boolean isComplete() {
        if (version == null || version != VERSION || courses == null) return false;
        for (CourseJson course : courses) {
            if (course == null || !course.isComplete()) return false;
        }
        return true;
    }

    List<LmsModels.CourseModules> toCourses() {
        List<LmsModels.CourseModules> result = new ArrayList<>();
        for (CourseJson course : courses) result.add(course.toCourse());
        return result;
    }

    static final class CourseJson {
        Long courseId;
        Long fetchedAt;
        List<ModuleJson> modules;

        static CourseJson of(LmsModels.CourseModules course) {
            CourseJson json = new CourseJson();
            json.courseId = course.courseId();
            json.fetchedAt = course.fetchedAt();
            json.modules = new ArrayList<>();
            for (LmsModels.Module module : course.modules()) {
                ModuleJson item = new ModuleJson();
                item.id = module.id();
                item.name = module.name();
                json.modules.add(item);
            }
            return json;
        }

        boolean isComplete() {
            if (courseId == null || fetchedAt == null || modules == null) return false;
            for (ModuleJson module : modules) {
                if (module == null || module.id == null || module.name == null) return false;
            }
            return true;
        }

        LmsModels.CourseModules toCourse() {
            List<LmsModels.Module> result = new ArrayList<>();
            for (ModuleJson module : modules) {
                result.add(new LmsModels.Module(module.id, module.name));
            }
            return new LmsModels.CourseModules(courseId, fetchedAt, result);
        }
    }

    static final class ModuleJson {
        Long id;
        String name;
    }
}
