#!/usr/bin/env python3
"""
Generate graphs for Assignment 4 Load Testing Results
- Read latency distributions
- Write latency distributions  
- Time intervals between reads and writes of same key
"""

import pandas as pd
import matplotlib.pyplot as plt
import numpy as np
from pathlib import Path

# Configuration - Update these paths to match your CSV files
CSV_FILES = {
    'W5R1': {
        '1%': 'w5r1-1.csv',
        '10%': 'w5r1-10.csv',
        '50%': 'w5r1-50.csv',
        '90%': 'w5r1-90.csv'
    },
    'W1R5': {
        '1%': 'w1r5-1.csv',
        '10%': 'w1r5-10.csv',
        '50%': 'w1r5-50.csv',
        '90%': 'w1r5-90.csv'
    },
    'W3R3': {
        '1%': 'w3r3-1.csv',
        '10%': 'w3r3-10.csv',
        '50%': 'w3r3-50.csv',
        '90%': 'w3r3-90.csv'
    },
    'Leaderless': {
        '1%': 'leaderless-1.csv',
        '10%': 'leaderless-10.csv',
        '50%': 'leaderless-50.csv',
        '90%': 'leaderless-90.csv'
    }
}

CONFIG_COLORS = {
    'W5R1': 'tab:blue',
    'W1R5': 'tab:orange',
    'W3R3': 'tab:green',
    'Leaderless': 'tab:red',
}

def load_csv(filepath):
    """Load CSV file with proper column names"""
    try:
        df = pd.read_csv(filepath)
        return df
    except Exception as e:
        print(f"Error loading {filepath}: {e}")
        return None

def plot_latency_distribution(df, title, output_file):
    """
    Create histogram showing latency distribution for reads and writes
    Shows long tail if it exists
    """
    fig, axes = plt.subplots(2, 1, figsize=(12, 10))
    
    # Separate reads and writes
    reads = df[df['op'] == 'READ']['latency_ms']
    writes = df[df['op'] == 'WRITE']['latency_ms']
    
    # Read latency distribution
    if len(reads) > 0:
        axes[0].hist(reads, bins=50, edgecolor='black', alpha=0.7, color='blue')
        axes[0].set_title(f'READ Latency Distribution\n(n={len(reads)}, mean={reads.mean():.1f}ms, median={reads.median():.1f}ms, p99={reads.quantile(0.99):.1f}ms)')
        axes[0].set_xlabel('Latency (ms)')
        axes[0].set_ylabel('Frequency')
        axes[0].axvline(reads.mean(), color='red', linestyle='--', label=f'Mean: {reads.mean():.1f}ms')
        axes[0].axvline(reads.median(), color='green', linestyle='--', label=f'Median: {reads.median():.1f}ms')
        axes[0].axvline(reads.quantile(0.99), color='orange', linestyle='--', label=f'P99: {reads.quantile(0.99):.1f}ms')
        axes[0].legend()
        axes[0].grid(True, alpha=0.3)
    else:
        axes[0].text(0.5, 0.5, 'No READ operations', ha='center', va='center', transform=axes[0].transAxes)
    
    # Write latency distribution
    if len(writes) > 0:
        axes[1].hist(writes, bins=50, edgecolor='black', alpha=0.7, color='orange')
        axes[1].set_title(f'WRITE Latency Distribution\n(n={len(writes)}, mean={writes.mean():.1f}ms, median={writes.median():.1f}ms, p99={writes.quantile(0.99):.1f}ms)')
        axes[1].set_xlabel('Latency (ms)')
        axes[1].set_ylabel('Frequency')
        axes[1].axvline(writes.mean(), color='red', linestyle='--', label=f'Mean: {writes.mean():.1f}ms')
        axes[1].axvline(writes.median(), color='green', linestyle='--', label=f'Median: {writes.median():.1f}ms')
        axes[1].axvline(writes.quantile(0.99), color='purple', linestyle='--', label=f'P99: {writes.quantile(0.99):.1f}ms')
        axes[1].legend()
        axes[1].grid(True, alpha=0.3)
    else:
        axes[1].text(0.5, 0.5, 'No WRITE operations', ha='center', va='center', transform=axes[1].transAxes)
    
    plt.suptitle(title, fontsize=14, fontweight='bold')
    plt.tight_layout()
    plt.savefig(output_file, dpi=150, bbox_inches='tight')
    plt.close()
    print(f"Saved: {output_file}")

def plot_latency_cdf(df, title, output_file):
    """
    Create CDF plot to show long tail behavior
    """
    fig, axes = plt.subplots(1, 2, figsize=(14, 6))
    
    reads = df[df['op'] == 'READ']['latency_ms'].sort_values()
    writes = df[df['op'] == 'WRITE']['latency_ms'].sort_values()
    
    # Read CDF
    if len(reads) > 0:
        cdf_reads = np.arange(1, len(reads) + 1) / len(reads)
        axes[0].plot(reads.values, cdf_reads, 'b-', linewidth=2)
        axes[0].set_title(f'READ Latency CDF (n={len(reads)})')
        axes[0].set_xlabel('Latency (ms)')
        axes[0].set_ylabel('Cumulative Probability')
        axes[0].grid(True, alpha=0.3)
        axes[0].axhline(0.5, color='green', linestyle='--', alpha=0.5, label='50th percentile')
        axes[0].axhline(0.99, color='orange', linestyle='--', alpha=0.5, label='99th percentile')
        axes[0].legend()
    
    # Write CDF
    if len(writes) > 0:
        cdf_writes = np.arange(1, len(writes) + 1) / len(writes)
        axes[1].plot(writes.values, cdf_writes, 'orange', linewidth=2)
        axes[1].set_title(f'WRITE Latency CDF (n={len(writes)})')
        axes[1].set_xlabel('Latency (ms)')
        axes[1].set_ylabel('Cumulative Probability')
        axes[1].grid(True, alpha=0.3)
        axes[1].axhline(0.5, color='green', linestyle='--', alpha=0.5, label='50th percentile')
        axes[1].axhline(0.99, color='orange', linestyle='--', alpha=0.5, label='99th percentile')
        axes[1].legend()
    
    plt.suptitle(title, fontsize=14, fontweight='bold')
    plt.tight_layout()
    plt.savefig(output_file, dpi=150, bbox_inches='tight')
    plt.close()
    print(f"Saved: {output_file}")

def plot_time_intervals(df, title, output_file):
    """
    Plot distribution of time intervals between reads and writes of the same key
    Uses the 'time_since_last_write_ms' column
    """
    fig, ax = plt.subplots(figsize=(12, 6))
    
    # Filter reads with valid time_since_last_write_ms (> 0)
    intervals = df[(df['op'] == 'READ') & (df['time_since_last_write_ms'] > 0)]['time_since_last_write_ms']
    
    if len(intervals) > 0:
        ax.hist(intervals, bins=50, edgecolor='black', alpha=0.7, color='green')
        ax.set_title(f'Time Interval Between Write and Subsequent Read of Same Key\n(n={len(intervals)}, mean={intervals.mean():.1f}ms, median={intervals.median():.1f}ms)')
        ax.set_xlabel('Time Since Last Write (ms)')
        ax.set_ylabel('Frequency')
        ax.axvline(intervals.mean(), color='red', linestyle='--', label=f'Mean: {intervals.mean():.1f}ms')
        ax.axvline(intervals.median(), color='blue', linestyle='--', label=f'Median: {intervals.median():.1f}ms')
        ax.legend()
        ax.grid(True, alpha=0.3)
    else:
        ax.text(0.5, 0.5, 'No valid time intervals found', ha='center', va='center', transform=ax.transAxes)
    
    plt.suptitle(title, fontsize=14, fontweight='bold')
    plt.tight_layout()
    plt.savefig(output_file, dpi=150, bbox_inches='tight')
    plt.close()
    print(f"Saved: {output_file}")

def plot_ratio_grouped_latency_cdf(all_data, ratio, output_file):
    """
    For a fixed write ratio (e.g. '10%'), plot READ and WRITE latency CDFs
    for all configurations on the same figure.
    """
    fig, axes = plt.subplots(1, 2, figsize=(14, 6))

    for config, config_data in all_data.items():
        df = config_data.get(ratio)
        if df is None:
            continue

        color = CONFIG_COLORS.get(config, None)

        # READ CDF
        reads = df[df['op'] == 'READ']['latency_ms'].sort_values()
        if len(reads) > 0:
            cdf_reads = np.arange(1, len(reads) + 1) / len(reads)
            axes[0].plot(reads.values, cdf_reads, label=config, color=color, linewidth=1.8)

        # WRITE CDF
        writes = df[df['op'] == 'WRITE']['latency_ms'].sort_values()
        if len(writes) > 0:
            cdf_writes = np.arange(1, len(writes) + 1) / len(writes)
            axes[1].plot(writes.values, cdf_writes, label=config, color=color, linewidth=1.8)

    # READ subplot formatting
    axes[0].set_title(f'READ Latency CDF — {ratio} Writes')
    axes[0].set_xlabel('Latency (ms)')
    axes[0].set_ylabel('Cumulative Probability')
    axes[0].axhline(0.5, color='gray', linestyle='--', alpha=0.5)
    axes[0].axhline(0.99, color='gray', linestyle='--', alpha=0.5)
    axes[0].grid(True, alpha=0.3)
    axes[0].legend()

    # WRITE subplot formatting
    axes[1].set_title(f'WRITE Latency CDF — {ratio} Writes')
    axes[1].set_xlabel('Latency (ms)')
    axes[1].set_ylabel('Cumulative Probability')
    axes[1].axhline(0.5, color='gray', linestyle='--', alpha=0.5)
    axes[1].axhline(0.99, color='gray', linestyle='--', alpha=0.5)
    axes[1].grid(True, alpha=0.3)
    axes[1].legend()

    plt.suptitle(f'{ratio} Writes - Latency CDF by Configuration', fontsize=14, fontweight='bold')
    plt.tight_layout()
    plt.savefig(output_file, dpi=150, bbox_inches='tight')
    plt.close()
    print(f"Saved: {output_file}")


def plot_ratio_grouped_intervals(all_data, ratio, output_file):
    """
    For a fixed write ratio, plot the distribution of time_since_last_write_ms
    for all configurations on one histogram (step-style).
    """
    fig, ax = plt.subplots(figsize=(12, 6))

    has_data = False
    for config, config_data in all_data.items():
        df = config_data.get(ratio)
        if df is None:
            continue

        intervals = df[(df['op'] == 'READ') &
                       (df['time_since_last_write_ms'] > 0)]['time_since_last_write_ms']

        if len(intervals) == 0:
            continue

        has_data = True
        color = CONFIG_COLORS.get(config, None)
        ax.hist(
            intervals,
            bins=50,
            histtype='step',
            linewidth=1.5,
            label=f'{config} (n={len(intervals)})',
            color=color,
            alpha=0.9
        )

    if has_data:
        ax.set_title(f'Time Interval Between Write and Read — {ratio} Writes')
        ax.set_xlabel('Time Since Last Write (ms)')
        ax.set_ylabel('Frequency')
        ax.grid(True, alpha=0.3)
        ax.legend()
    else:
        ax.text(0.5, 0.5, 'No valid intervals found', ha='center', va='center', transform=ax.transAxes)

    plt.tight_layout()
    plt.savefig(output_file, dpi=150, bbox_inches='tight')
    plt.close()
    print(f"Saved: {output_file}")

def plot_ratio_grouped_latency_hist(all_data, ratio, output_file):
    """
    For a fixed write ratio (e.g. '1%'), plot READ and WRITE latency
    histograms for all configurations on the same figure.

    This directly satisfies the requirement:
    'Distribution of latency for reads and separately for writes.'
    """
    fig, axes = plt.subplots(1, 2, figsize=(14, 6))

    has_read = False
    has_write = False

    for config, config_data in all_data.items():
        df = config_data.get(ratio)
        if df is None:
            continue

        color = CONFIG_COLORS.get(config, None)

        # READ histogram
        reads = df[df['op'] == 'READ']['latency_ms']
        if len(reads) > 0:
            has_read = True
            axes[0].hist(
                reads,
                bins=50,
                histtype='step',
                linewidth=1.5,
                label=f'{config} (n={len(reads)})',
                color=color,
                alpha=0.9,
            )

        # WRITE histogram
        writes = df[df['op'] == 'WRITE']['latency_ms']
        if len(writes) > 0:
            has_write = True
            axes[1].hist(
                writes,
                bins=50,
                histtype='step',
                linewidth=1.5,
                label=f'{config} (n={len(writes)})',
                color=color,
                alpha=0.9,
            )

    # Format READ subplot
    if has_read:
        axes[0].set_title(f'READ Latency Distribution — {ratio} Writes')
        axes[0].set_xlabel('Latency (ms)')
        axes[0].set_ylabel('Frequency')
        axes[0].grid(True, alpha=0.3)
        axes[0].legend()
    else:
        axes[0].text(0.5, 0.5, 'No READ data',
                     ha='center', va='center', transform=axes[0].transAxes)

    # Format WRITE subplot
    if has_write:
        axes[1].set_title(f'WRITE Latency Distribution — {ratio} Writes')
        axes[1].set_xlabel('Latency (ms)')
        axes[1].set_ylabel('Frequency')
        axes[1].grid(True, alpha=0.3)
        axes[1].legend()
    else:
        axes[1].text(0.5, 0.5, 'No WRITE data',
                     ha='center', va='center', transform=axes[1].transAxes)

    plt.suptitle(f'{ratio} Writes - Latency Distribution by Configuration',
                 fontsize=14, fontweight='bold')
    plt.tight_layout()
    plt.savefig(output_file, dpi=150, bbox_inches='tight')
    plt.close()
    print(f"Saved: {output_file}")

def plot_stale_reads_by_ratio(all_data, output_prefix="stale_reads"):
    """
    For each write ratio (1%, 10%, 50%, 90%), create a bar chart of
    stale-read counts grouped by configuration.
    """
    configs = list(all_data.keys())
    ratios = ['1%', '10%', '50%', '90%']

    for ratio in ratios:
        counts = []
        for config in configs:
            df = all_data[config].get(ratio)
            if df is not None and 'stale' in df.columns:
                count = df[(df['op'] == 'READ') & (df['stale'] == 1)].shape[0]
            else:
                count = 0
            counts.append(count)

        plt.figure(figsize=(6, 4))
        plt.bar(configs, counts)
        plt.xlabel('Configuration')
        plt.ylabel('Stale Reads Count')
        plt.title(f'Stale Reads by Configuration — {ratio} Writes')
        plt.grid(True, axis='y', alpha=0.3)
        outfile = f"{output_prefix}_{ratio.replace('%', 'pct')}.png"
        plt.tight_layout()
        plt.savefig(outfile, dpi=150)
        plt.close()
        print(f"Saved: {outfile}")

def plot_comparison_summary(all_data, output_file):
    """
    Create summary comparison chart across all configurations
    """
    fig, axes = plt.subplots(2, 2, figsize=(16, 12))
    
    configs = list(all_data.keys())
    ratios = ['1%', '10%', '50%', '90%']
    
    # Throughput comparison
    ax = axes[0, 0]
    x = np.arange(len(ratios))
    width = 0.2
    for i, config in enumerate(configs):
        throughputs = []
        for ratio in ratios:
            if ratio in all_data[config] and all_data[config][ratio] is not None:
                df = all_data[config][ratio]
                duration_s = (df['epoch_ms'].max() - df['epoch_ms'].min()) / 1000
                throughput = len(df) / max(duration_s, 0.001)
                throughputs.append(throughput)
            else:
                throughputs.append(0)
        ax.bar(x + i*width, throughputs, width, label=config)
    ax.set_xlabel('Write Percentage')
    ax.set_ylabel('Throughput (req/s)')
    ax.set_title('Throughput Comparison')
    ax.set_xticks(x + width * 1.5)
    ax.set_xticklabels(ratios)
    ax.legend()
    ax.grid(True, alpha=0.3)
    
    # Stale reads comparison
    ax = axes[0, 1]
    for i, config in enumerate(configs):
        stale_reads = []
        for ratio in ratios:
            if ratio in all_data[config] and all_data[config][ratio] is not None:
                df = all_data[config][ratio]
                stale_count = df[(df['op'] == 'READ') & (df['stale'] == 1)].shape[0]
                stale_reads.append(stale_count)
            else:
                stale_reads.append(0)
        ax.bar(x + i*width, stale_reads, width, label=config)
    ax.set_xlabel('Write Percentage')
    ax.set_ylabel('Stale Reads Count')
    ax.set_title('Stale Reads Comparison')
    ax.set_xticks(x + width * 1.5)
    ax.set_xticklabels(ratios)
    ax.legend()
    ax.grid(True, alpha=0.3)
    
    # Mean read latency comparison
    ax = axes[1, 0]
    for i, config in enumerate(configs):
        read_latencies = []
        for ratio in ratios:
            if ratio in all_data[config] and all_data[config][ratio] is not None:
                df = all_data[config][ratio]
                reads = df[df['op'] == 'READ']['latency_ms']
                read_latencies.append(reads.mean() if len(reads) > 0 else 0)
            else:
                read_latencies.append(0)
        ax.bar(x + i*width, read_latencies, width, label=config)
    ax.set_xlabel('Write Percentage')
    ax.set_ylabel('Mean Read Latency (ms)')
    ax.set_title('Mean Read Latency Comparison')
    ax.set_xticks(x + width * 1.5)
    ax.set_xticklabels(ratios)
    ax.legend()
    ax.grid(True, alpha=0.3)
    
    # Mean write latency comparison
    ax = axes[1, 1]
    for i, config in enumerate(configs):
        write_latencies = []
        for ratio in ratios:
            if ratio in all_data[config] and all_data[config][ratio] is not None:
                df = all_data[config][ratio]
                writes = df[df['op'] == 'WRITE']['latency_ms']
                write_latencies.append(writes.mean() if len(writes) > 0 else 0)
            else:
                write_latencies.append(0)
        ax.bar(x + i*width, write_latencies, width, label=config)
    ax.set_xlabel('Write Percentage')
    ax.set_ylabel('Mean Write Latency (ms)')
    ax.set_title('Mean Write Latency Comparison')
    ax.set_xticks(x + width * 1.5)
    ax.set_xticklabels(ratios)
    ax.legend()
    ax.grid(True, alpha=0.3)
    
    plt.suptitle('Overall Performance Comparison', fontsize=16, fontweight='bold')
    plt.tight_layout()
    plt.savefig(output_file, dpi=150, bbox_inches='tight')
    plt.close()
    print(f"Saved: {output_file}")

def generate_statistics_report(all_data, output_file):
    """
    Generate a text report with key statistics
    """
    with open(output_file, 'w') as f:
        f.write("=" * 80 + "\n")
        f.write("LOAD TESTING STATISTICS REPORT\n")
        f.write("=" * 80 + "\n\n")
        
        for config, ratios in all_data.items():
            f.write(f"\n{'='*40}\n")
            f.write(f"Configuration: {config}\n")
            f.write(f"{'='*40}\n")
            
            for ratio, df in ratios.items():
                if df is None:
                    continue
                    
                f.write(f"\n--- Write Percentage: {ratio} ---\n")
                
                reads = df[df['op'] == 'READ']
                writes = df[df['op'] == 'WRITE']
                stale_reads = df[(df['op'] == 'READ') & (df['stale'] == 1)]
                
                f.write(f"Total Operations: {len(df)}\n")
                f.write(f"Read Operations: {len(reads)}\n")
                f.write(f"Write Operations: {len(writes)}\n")
                f.write(f"Stale Reads: {len(stale_reads)}\n")
                
                if len(reads) > 0:
                    f.write(f"\nRead Latency (ms):\n")
                    f.write(f"  Mean: {reads['latency_ms'].mean():.2f}\n")
                    f.write(f"  Median: {reads['latency_ms'].median():.2f}\n")
                    f.write(f"  P99: {reads['latency_ms'].quantile(0.99):.2f}\n")
                    f.write(f"  Min: {reads['latency_ms'].min()}\n")
                    f.write(f"  Max: {reads['latency_ms'].max()}\n")
                
                if len(writes) > 0:
                    f.write(f"\nWrite Latency (ms):\n")
                    f.write(f"  Mean: {writes['latency_ms'].mean():.2f}\n")
                    f.write(f"  Median: {writes['latency_ms'].median():.2f}\n")
                    f.write(f"  P99: {writes['latency_ms'].quantile(0.99):.2f}\n")
                    f.write(f"  Min: {writes['latency_ms'].min()}\n")
                    f.write(f"  Max: {writes['latency_ms'].max()}\n")
                
                intervals = df[(df['op'] == 'READ') & (df['time_since_last_write_ms'] > 0)]['time_since_last_write_ms']
                if len(intervals) > 0:
                    f.write(f"\nTime Since Last Write (ms):\n")
                    f.write(f"  Mean: {intervals.mean():.2f}\n")
                    f.write(f"  Median: {intervals.median():.2f}\n")
                    f.write(f"  Min: {intervals.min()}\n")
                    f.write(f"  Max: {intervals.max()}\n")
                
                f.write("\n")
        
    print(f"Saved: {output_file}")

def main():
    print("Loading CSV files...")
    
    # Load all data
    all_data = {}
    for config, files in CSV_FILES.items():
        all_data[config] = {}
        for ratio, filepath in files.items():
            df = load_csv(filepath)
            all_data[config][ratio] = df
            if df is not None:
                print(f"  Loaded {config} {ratio}: {len(df)} records")
    
    print("\nGenerating graphs...")
    
    # Generate individual graphs for each configuration and ratio
    for config, ratios in all_data.items():
        for ratio, df in ratios.items():
            if df is None:
                print(f"  Skipping {config} {ratio} (file not found)")
                continue
            
            # Latency distribution histograms
            plot_latency_distribution(
                df, 
                f'{config} - {ratio} Writes - Latency Distribution',
                f'{config.lower()}_{ratio.replace("%", "pct")}_latency_dist.png'
            )
            
            # Latency CDF (shows long tail)
            plot_latency_cdf(
                df,
                f'{config} - {ratio} Writes - Latency CDF (Long Tail)',
                f'{config.lower()}_{ratio.replace("%", "pct")}_latency_cdf.png'
            )
            
            # Time intervals
            plot_time_intervals(
                df,
                f'{config} - {ratio} Writes - Read-Write Time Intervals',
                f'{config.lower()}_{ratio.replace("%", "pct")}_intervals.png'
            )

    print("\nGenerating ratio-grouped graphs...")

    ratios = ['1%', '10%', '50%', '90%']
    for ratio in ratios:
        ratio_slug = ratio.replace('%', 'pct')

        # Latency CDFs (reads + writes) grouped by configuration
        plot_ratio_grouped_latency_cdf(
            all_data,
            ratio,
            f'group_{ratio_slug}_latency_cdf.png'
        )

        # Time-interval distribution grouped by configuration
        plot_ratio_grouped_intervals(
            all_data,
            ratio,
            f'group_{ratio_slug}_intervals.png'
        )

        # Latency DISTRIBUTION histograms (reads + writes) grouped by configuration
        plot_ratio_grouped_latency_hist(
            all_data,
            ratio,
            f'group_{ratio_slug}_latency_hist.png'
        )


    
    # Generate comparison summary
    plot_comparison_summary(all_data, 'comparison_summary.png')

    # Per-ratio stale-read bar charts
    plot_stale_reads_by_ratio(all_data)
    
    # Generate statistics report
    generate_statistics_report(all_data, 'statistics_report.txt')
    
    print("\nDone! All graphs and reports generated.")

if __name__ == "__main__":
    main()
