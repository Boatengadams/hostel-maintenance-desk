import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { Dialog } from "./Dialog";

describe("Dialog", () => {
  it("closes on a press that starts and ends on the scrim, but not on a drag that started inside", () => {
    const onClose = vi.fn();
    render(
      <Dialog open onClose={onClose} title="Reason">
        <textarea aria-label="Reason text" />
      </Dialog>,
    );
    const dialog = screen.getByRole("dialog");
    // Text selection started in the textarea, released on the scrim: the click lands on the <dialog>.
    fireEvent.pointerDown(screen.getByLabelText("Reason text"));
    fireEvent.click(dialog);
    expect(onClose).not.toHaveBeenCalled();
    // A real tap on the scrim.
    fireEvent.pointerDown(dialog);
    fireEvent.click(dialog);
    expect(onClose).toHaveBeenCalledTimes(1);
  });
});
