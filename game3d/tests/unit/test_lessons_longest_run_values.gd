## Lessons.longest_run: a fractional loss counts, a non-number ends the run instead of raising a script error.
extends GutTest


func test_fractional_losses_make_a_run() -> void:
	assert_eq(Lessons.longest_run([-0.5, -0.5]), 2, "two half-unit losses are a run of two")
	assert_eq(Lessons.longest_run([-1.0, -2.5, 3]), 2, "floats below zero count, a win ends the run")


func test_non_number_breaks_the_run() -> void:
	assert_eq(Lessons.longest_run([-1, null, -1]), 1, "null is not a loss")
	assert_eq(Lessons.longest_run(["x", -1]), 1, "a string is not a loss")


func test_zero_breaks_the_run() -> void:
	assert_eq(Lessons.longest_run([-1, 0, -2, -3]), 2)


func test_empty_list() -> void:
	assert_eq(Lessons.longest_run([]), 0)
