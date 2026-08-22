# conftest.py — ensures the project root is on sys.path so `from app import
# ...` resolves in the test modules regardless of how pytest is invoked
# (`pytest`, `python -m pytest`, from a different cwd, etc.). Not
# Morarix-specific — just Python packaging plumbing.
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
