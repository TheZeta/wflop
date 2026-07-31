#!/usr/bin/env python3
import argparse
import json
import math
import sys
from pathlib import Path


def calculate_mean_speed(A: float, k: float) -> float:
    """Calculates mean wind speed from Weibull scale (A) and shape (k) parameters."""
    if k <= 0:
        return 0.0
    return A * math.gamma(1.0 + (1.0 / k))


def parse_gwc_file(file_path: Path, target_roughness: float, target_hub_height: float):
    """Parses a WAsP GWC/LIB file and extracts wind profiles for given roughness and height."""
    with open(file_path, "r", encoding="utf-8") as f:
        lines = [line.strip() for line in f if line.strip()]

    if len(lines) < 4:
        raise ValueError("Invalid GWC file format: Header is incomplete.")

    # Line 2: dimensions (num_roughness, num_heights, num_sectors)
    dimensions = list(map(int, lines[1].split()))
    num_roughness, num_heights, num_sectors = dimensions[0], dimensions[1], dimensions[2]

    # Line 3: Roughness lengths
    roughness_lengths = list(map(float, lines[2].split()))
    # Line 4: Heights
    heights = list(map(float, lines[3].split()))

    # Find closest roughness index
    r_idx = min(range(num_roughness), key=lambda i: abs(roughness_lengths[i] - target_roughness))
    # Find closest height index
    h_idx = min(range(num_heights), key=lambda i: abs(heights[i] - target_hub_height))

    actual_roughness = roughness_lengths[r_idx]
    actual_height = heights[h_idx]

    if abs(actual_roughness - target_roughness) > 0.01:
        print(f"[Warning] Exact roughness {target_roughness}m not found. Using closest: {actual_roughness}m", file=sys.stderr)
    if abs(actual_height - target_hub_height) > 1.0:
        print(f"[Warning] Exact hub height {target_hub_height}m not found. Using closest: {actual_height}m", file=sys.stderr)

    # Locate the target roughness block in text lines
    # Header takes 4 lines. Each roughness block takes: 1 (frequencies) + 2 * num_heights lines
    lines_per_block = 1 + (2 * num_heights)
    block_start_idx = 4 + (r_idx * lines_per_block)

    # Line 1 of block: Frequencies for each sector (%)
    freq_line = list(map(float, lines[block_start_idx].split()))

    # Weibull A and k lines for target height index
    # Inside the block: A line is at offset 1 + (2 * h_idx), k line is at 1 + (2 * h_idx) + 1
    a_line_idx = block_start_idx + 1 + (2 * h_idx)
    k_line_idx = a_line_idx + 1

    a_values = list(map(float, lines[a_line_idx].split()))
    k_values = list(map(float, lines[k_line_idx].split()))

    # Sector angles (e.g., 12 sectors -> 0, 30, 60, ..., 330)
    angle_step = 360 // num_sectors

    wind_profiles = []
    for s in range(num_sectors):
        angle = s * angle_step
        probability = round(freq_line[s] / 100.0, 4)
        mean_speed = round(calculate_mean_speed(a_values[s], k_values[s]), 2)

        wind_profiles.append({
            "speed": mean_speed,
            "angle": angle,
            "probability": probability
        })

    return wind_profiles, actual_roughness, actual_height


def main():
    parser = argparse.ArgumentParser(
        description="Extract wind scenarios from a GWC/LIB file and output a JSON problem specification for WFLOP."
    )

    # Required Positional / File Argument
    parser.add_argument("--gwc", type=Path, required=True, help="Path to the .gwc or .lib file from Global Wind Atlas")
    parser.add_argument("--output", type=Path, default=Path("problem_instance.json"), help="Output JSON file path")

    # WFLOP Problem Instance Parameters
    parser.add_argument("--rotorRadius", type=float, default=40.0, help="Rotor radius in meters (default: 40.0)")
    parser.add_argument("--hubHeight", type=float, default=100.0, help="Hub height in meters (default: 100.0)")
    parser.add_argument("--rotorEfficiency", type=float, default=0.9, help="Rotor efficiency factor (default: 0.9)")
    parser.add_argument("--thrustCoefficient", type=float, default=0.8, help="Thrust coefficient CT (default: 0.8)")
    parser.add_argument("--airDensity", type=float, default=1.225, help="Air density in kg/m3 (default: 1.225)")
    parser.add_argument("--surfaceRoughness", type=float, default=0.1, help="Surface roughness length in meters (default: 0.1)")
    parser.add_argument("--gridWidth", type=float, default=200.0, help="Grid cell width/spacing in meters (default: 200.0)")
    parser.add_argument("--dimension", type=int, default=10, help="Grid dimension size NxN (default: 10)")
    parser.add_argument("--numberOfTurbines", type=int, default=20, help="Number of turbines to place (default: 20)")

    args = parser.parse_args()

    if not args.gwc.exists():
        print(f"Error: File {args.gwc} does not exist.", file=sys.stderr)
        sys.exit(1)

    try:
        wind_profiles, actual_roughness, actual_height = parse_gwc_file(
            args.gwc, args.surfaceRoughness, args.hubHeight
        )
    except Exception as e:
        print(f"Failed to parse GWC file: {e}", file=sys.stderr)
        sys.exit(1)

    # Build final JSON dictionary
    problem_data = {
        "rotorRadius": args.rotorRadius,
        "hubHeight": actual_height,
        "rotorEfficiency": args.rotorEfficiency,
        "thrustCoefficient": args.thrustCoefficient,
        "airDensity": args.airDensity,
        "surfaceRoughness": actual_roughness,
        "gridWidth": args.gridWidth,
        "dimension": args.dimension,
        "numberOfTurbines": args.numberOfTurbines,
        "windProfiles": wind_profiles
    }

    # Ensure destination directory exists before writing
    args.output.parent.mkdir(parents=True, exist_ok=True)

    # Write to JSON file
    with open(args.output, "w", encoding="utf-8") as f:
        json.dump(problem_data, f, indent=2)

    print(f"Successfully generated problem instance at '{args.output}' with {len(wind_profiles)} wind profiles.")


if __name__ == "__main__":
    main()
