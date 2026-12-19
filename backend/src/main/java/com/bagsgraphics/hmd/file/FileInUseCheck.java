package com.bagsgraphics.hmd.file;

import java.util.Optional;
import java.util.UUID;

/** Other modules say "this file is part of one of my records" (returns a reason), so it can't be deleted by its uploader. */
public interface FileInUseCheck {

    Optional<String> inUse(UUID fileId);
}
